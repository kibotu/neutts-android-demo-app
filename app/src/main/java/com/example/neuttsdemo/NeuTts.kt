package com.example.neuttsdemo

/**
 * Thin JNI wrapper over the NeuTTS C API (see cpp/neuttsjni.cpp). One model and one
 * voice live in native code for the app's lifetime; synthesis calls run one at a time.
 * [nativeSynthesizeStream] blocks its calling thread and drives [StreamCallback] on it.
 */
object NeuTts {

    init {
        System.loadLibrary("neuttsjni")
    }

    /** Library version, e.g. "2.1.0". */
    external fun nativeVersion(): String

    /** The last failure's message on this thread, or a generic string. */
    external fun nativeLastError(): String

    /** Open the model. Paths are real files (assets are copied out first). */
    external fun nativeOpen(backbonePath: String, decoderPath: String, dataDir: String,
                            threads: Int, telemetry: Int): Boolean

    external fun nativeClose()

    external fun nativeSupportsLanguage(language: String): Boolean

    /** Open a stock or cloned voice by its .mtv path, transcript and language. */
    external fun nativeOpenVoice(voicePath: String, transcript: String, language: String): Boolean

    external fun nativeCloseVoice()

    /** Whole-buffer synthesis: 24 kHz mono floats in [-1, 1], or null on failure. */
    external fun nativeSynthesize(text: String, language: String, seed: Long): FloatArray?

    /** Streaming synthesis. Blocks until done; [StreamCallback] fires on this thread. */
    external fun nativeSynthesizeStream(text: String, language: String, seed: Long,
                                        sentences: Boolean, listener: StreamCallback): Int

    /** Ask a running stream to stop at its next audio chunk. */
    external fun nativeCancelStream()

    /** The text as the front-end reads it (numbers, dates, symbols spelled out). */
    external fun nativeNormalise(text: String, language: String): String?

    /**
     * Make a voice from a recording. [samples] are mono floats in [-1, 1] at [sampleRate] Hz.
     * Writes the .mtv to [outPath]; returns a neutts_status (0 = ok) and writes warning bits
     * into [warnings][0].
     */
    external fun nativeCloneVoice(encoderPath: String, samples: FloatArray, sampleRate: Int,
                                  transcript: String, language: String, outPath: String,
                                  warnings: IntArray): Int
}

/** Callbacks for [NeuTts.nativeSynthesizeStream]; they run on the synthesis thread. */
interface StreamCallback {
    fun onAudio(samples: FloatArray)
    fun onWord(index: Int, text: String, startS: Double, endS: Double)
    fun onDone(status: Int, error: String?)
}