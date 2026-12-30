package com.example.neuttsdemo

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.util.Log
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Plays 24 kHz mono float PCM through an [AudioTrack]. Both whole-buffer and streamed
 * speech go through one queue + thread. Each [begin] makes a fresh [Session] that its
 * thread owns, so a stale thread from a previous session can never clobber the current
 * one's state (the old design shared one `running` flag and raced).
 *
 * If a `dump-on` marker exists in [dumpDir], every played utterance is also written
 * there as raw 16-bit little-endian PCM (`dump.pcm`) for offline analysis.
 */
class AudioPlayer(private val dumpDir: File? = null) {

    companion object {
        const val TAG = "NeuTtsPlayer"
        const val SAMPLE_RATE = 24000
        private const val CHANNEL = AudioFormat.CHANNEL_OUT_MONO
        private const val ENCODING = AudioFormat.ENCODING_PCM_FLOAT
    }

    private class Session {
        val queue = ArrayBlockingQueue<FloatArray>(128)
        val halt = AtomicBoolean(false)
        @Volatile var running = true
        var onFinished: (() -> Unit)? = null
        var thread: Thread? = null
    }

    @Volatile private var session: Session? = null

    /** Play one whole buffer. */
    fun play(samples: FloatArray, onFinished: () -> Unit) {
        begin()
        session?.queue?.put(samples)
        end(onFinished)
    }

    /** Start a streaming session; feed it with [push], finish with [end]. */
    fun begin() {
        val old = session
        val s = Session()
        session = s
        s.thread = Thread { run(s) }
        s.thread?.start()
        old?.let { it.halt.set(true); runCatching { it.thread?.interrupt() } }
    }

    fun push(samples: FloatArray) {
        val s = session ?: return
        if (!s.running) {
            Log.w(TAG, "push: session not running, dropped ${samples.size} samples")
            return
        }
        if (!s.queue.offer(samples, 500, TimeUnit.MILLISECONDS))
            Log.w(TAG, "push: queue full, dropped ${samples.size} samples")
    }

    /** Signal that no more audio is coming; [onFinished] fires once the queue drains. */
    fun end(onFinished: () -> Unit) {
        val s = session ?: return
        s.onFinished = onFinished
        if (s.running) s.queue.put(FloatArray(0))
    }

    fun stop() {
        val s = session ?: return
        session = null
        s.halt.set(true)
        s.running = false
        s.queue.clear()
        runCatching { s.thread?.interrupt() }
    }

    private fun run(s: Session) {
        val format = AudioFormat.Builder()
            .setSampleRate(SAMPLE_RATE).setEncoding(ENCODING).setChannelMask(CHANNEL).build()
        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
        val minBuf = AudioTrack.getMinBufferSize(SAMPLE_RATE, CHANNEL, ENCODING)
        val track = AudioTrack.Builder()
            .setAudioFormat(format)
            .setAudioAttributes(attributes)
            .setBufferSizeInBytes(maxOf(minBuf, SAMPLE_RATE) * 4)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
        val dump = dumpDir != null && File(dumpDir, "dump-on").exists()
        var chunks = 0
        var samples = 0L
        var written = 0L
        var reason = "loop-end"
        var out: java.io.OutputStream? = null
        try {
            if (dump) out = File(dumpDir, "dump.pcm").outputStream()
            track.play()
            while (!s.halt.get()) {
                val chunk = s.queue.poll(80, TimeUnit.MILLISECONDS) ?: continue
                if (chunk.isEmpty()) { reason = "sentinel"; break }
                val w = track.write(chunk, 0, chunk.size, AudioTrack.WRITE_BLOCKING)
                if (w != chunk.size) Log.w(TAG, "track.write wrote $w of ${chunk.size}")
                if (w > 0) written += w
                if (out != null && w > 0) out.write(pcm16(chunk, w))
                chunks++
                samples += chunk.size
            }
            if (s.halt.get()) reason = "halt"
        } catch (t: Throwable) {
            reason = "exception"
            Log.e(TAG, "player loop failed after $chunks chunks ($samples samples)", t)
        } finally {
            runCatching { out?.close() }
            // stop() can discard whatever is still in the AudioTrack buffer; let the
            // playback head catch up first, or the last ~buffer-length of speech is lost.
            if (reason == "sentinel") {
                val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(written / SAMPLE_RATE + 2)
                while (track.playbackHeadPosition.toLong() < written && !s.halt.get() &&
                    System.nanoTime() < deadline) Thread.sleep(20)
            }
            runCatching { track.stop() }
            runCatching { track.release() }
            s.running = false
            Log.i(TAG, "player exit: reason=$reason chunks=$chunks samples=$samples written=$written")
            val done = s.onFinished
            s.onFinished = null
            if (!s.halt.get() && session === s) done?.invoke()
        }
    }

    private fun pcm16(chunk: FloatArray, n: Int): ByteArray {
        val buf = ByteBuffer.allocate(n * 2).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until n) {
            val v = (chunk[i].coerceIn(-1f, 1f) * 32767f).toInt()
            buf.putShort(v.toShort())
        }
        return buf.array()
    }
}