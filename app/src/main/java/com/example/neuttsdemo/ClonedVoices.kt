package com.example.neuttsdemo

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Remembers the voices cloned on this device (name, transcript, language) across launches. */
object ClonedVoices {

    private fun file(context: Context) = File(context.filesDir, "voices/cloned.json")

    fun load(context: Context): List<Voice> {
        val f = file(context)
        if (!f.exists()) return emptyList()
        return runCatching {
            val arr = JSONArray(f.readText())
            (0 until arr.length()).map {
                val o = arr.getJSONObject(it)
                Voice(o.getString("name"), o.getString("language"), o.getString("transcript"), cloned = true)
            }
        }.getOrDefault(emptyList())
    }

    fun save(context: Context, cloned: List<Voice>) {
        val arr = JSONArray()
        for (v in cloned) {
            arr.put(JSONObject().put("name", v.name).put("language", v.language).put("transcript", v.transcript))
        }
        file(context).parentFile?.mkdirs()
        file(context).writeText(arr.toString())
    }
}