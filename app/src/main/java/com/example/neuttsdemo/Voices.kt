package com.example.neuttsdemo

import android.content.res.AssetManager
import org.json.JSONObject

/** A voice the engine can speak in: a stock .mtv or one cloned on the device. */
data class Voice(
    val name: String,
    val language: String,
    val transcript: String,
    val cloned: Boolean = false,
) {
    val label: String get() = if (cloned) "$name (cloned)" else name
}

/** The nine languages NeuTTS Mini 1 speaks, for the picker. */
object Languages {
    val codes = listOf("en", "de", "es", "fr", "it", "ja", "ko", "pt", "zh")
    private val names = mapOf(
        "en" to "English", "de" to "German", "es" to "Spanish", "fr" to "French",
        "it" to "Italian", "ja" to "Japanese", "ko" to "Korean", "pt" to "Portuguese",
        "zh" to "Chinese",
    )
    fun label(code: String): String = names[code] ?: code
}

/** Reads the stock voices from assets/voices/voices.json. */
object Voices {

    fun loadStock(assetManager: AssetManager): List<Voice> {
        val text = assetManager.open("voices/voices.json").bufferedReader().use { it.readText() }
        val json = JSONObject(text)
        val out = ArrayList<Voice>()
        val keys = json.keys()
        while (keys.hasNext()) {
            val name = keys.next()
            val o = json.getJSONObject(name)
            // Skip voices a later release replaced; they still work but are deprecated.
            if (o.has("replaced_by")) continue
            out += Voice(name, o.getString("language"), o.getString("transcript"))
        }
        return out.sortedBy { it.name }
    }
}