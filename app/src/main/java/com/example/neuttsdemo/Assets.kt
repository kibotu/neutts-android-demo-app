package com.example.neuttsdemo

import android.content.Context
import android.content.res.AssetManager
import java.io.File

/**
 * The engine opens models and voices by file path, but assets are not files, so everything
 * is copied out of assets into the files dir once. Models are large, so each copy is
 * guarded by a marker file and skipped on later launches.
 *
 * The bundled assets hold the GGUF models, the stock voices and voices.json (this app),
 * and neutts-data (merged in from the NeuTTS AAR).
 */
object Assets {

    fun backbone(files: File) = File(files, "models/neutts-backbone-q8_0.gguf")
    fun decoder(files: File) = File(files, "models/neutts-decoder-q8_0.gguf")
    fun encoder(files: File) = File(files, "models/neutts-voice-encoder-q8_0.gguf")
    fun dataDir(files: File) = File(files, "neutts-data")
    fun stockVoice(files: File, name: String) = File(files, "voices/$name.mtv")
    fun clonedVoice(files: File, name: String) = File(files, "voices/cloned/$name.mtv")

    // The model weights are NOT here: they are gated, so the app downloads them
    // into filesDir/models at runtime (see Models.kt). Only the small, open
    // pieces ship in the APK.
    fun ensureCopied(context: Context) {
        val files = context.filesDir
        copyDirIfNeeded(context.assets, "voices", File(files, "voices"))
        copyDirIfNeeded(context.assets, "neutts-data", dataDir(files))
    }

    private fun copyDirIfNeeded(am: AssetManager, assetPath: String, target: File) {
        val marker = File(target.absoluteParentFile(), ".${target.name}.done")
        if (marker.exists()) return
        target.mkdirs()
        copy(am, assetPath, target)
        marker.writeText("")
    }

    private fun copy(am: AssetManager, assetPath: String, target: File) {
        // AssetManager.list() is null for a file on most Android, but returns an empty array
        // on some; treat null-or-empty as a file, or leaf assets get mkdir'd into folders.
        val children = am.list(assetPath)
        if (children != null && children.isNotEmpty()) {   // a folder
            target.mkdirs()
            for (child in children) copy(am, "$assetPath/$child", File(target, child))
        } else {                                           // a file
            target.parentFile?.mkdirs()
            am.open(assetPath).use { input -> target.outputStream().use { output -> input.copyTo(output) } }
        }
    }

    private fun File.absoluteParentFile(): File = parentFile ?: this
}