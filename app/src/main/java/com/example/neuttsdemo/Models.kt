package com.example.neuttsdemo

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlin.coroutines.coroutineContext

/**
 * The ~224 MB model weights are gated on Hugging Face, so the app fetches them
 * itself on first launch instead of shipping them in the APK. They land in
 * filesDir/models — the same paths the engine opens. Writes go to a .part file
 * and are renamed, so an existing file always means a complete download.
 */
object Models {

    private const val TAG = "NeuTtsDemo"
    private const val REPO = "neuphonic/neutts-mini-1"

    /** Paths under models/ that the engine needs. */
    private val FILES = listOf(
        "neutts-backbone-q8_0.gguf",
        "neutts-decoder-q8_0.gguf",
        "neutts-voice-encoder-q8_0.gguf",
        "japanese/char.bin",
        "japanese/COPYING",
        "japanese/left-id.def",
        "japanese/matrix.bin",
        "japanese/pos-id.def",
        "japanese/rewrite.def",
        "japanese/right-id.def",
        "japanese/sys.dic",
        "japanese/unk.dic",
    )

    val fileCount: Int get() = FILES.size

    fun present(dir: File): Boolean = FILES.all { File(dir, it).isFile }

    /**
     * Downloads every missing file. [onProgress] receives how many files are
     * done, the current file's name, and the current file's 0..1 fraction.
     */
    suspend fun download(dir: File, token: String, onProgress: (Int, String, Float) -> Unit): Result<Int> =
        withContext(Dispatchers.IO) {
            runCatching {
                var done = 0
                for (rel in FILES) {
                    coroutineContext.ensureActive()
                    val target = File(dir, rel)
                    if (target.isFile) {
                        done++
                        onProgress(done, rel, 1f)
                        continue
                    }
                    target.parentFile?.mkdirs()
                    fetch(token, "https://huggingface.co/$REPO/resolve/main/$rel", target) { frac ->
                        onProgress(done, rel, frac)
                    }
                    done++
                    Log.i(TAG, "models: downloaded $rel")
                }
                Log.i(TAG, "models: download complete (${FILES.size} files)")
                done
            }
        }

    private fun fetch(token: String, url: String, target: File, onFraction: (Float) -> Unit) {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            setRequestProperty("Authorization", "Bearer $token")
            setRequestProperty("User-Agent", "neutts-android-demo")
            instanceFollowRedirects = true
            connectTimeout = 15_000
            readTimeout = 60_000
        }
        try {
            val code = conn.responseCode
            if (code != 200) error("HTTP $code")
            val total = conn.contentLengthLong.coerceAtLeast(1)
            val part = File(target.path + ".part")
            part.outputStream().use { out ->
                conn.inputStream.use { input ->
                    val buf = ByteArray(64 * 1024)
                    var read = 0L
                    var lastPct = -1
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        read += n
                        val pct = (read * 100 / total).toInt()
                        if (pct != lastPct) { lastPct = pct; onFraction(read.toFloat() / total) }
                    }
                }
            }
            if (!part.renameTo(target)) error("could not finish $target")
        } finally {
            conn.disconnect()
        }
    }
}