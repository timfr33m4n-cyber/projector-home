package com.projectorhome.launcher

import android.content.Context
import org.json.JSONObject
import java.io.File

/** Downloads Bing's recent daily wallpapers and keeps them on the projector. */
object Bing {
    private const val KEEP = 16
    const val REFRESH_MS = 12 * 60 * 60 * 1000L

    fun dir(context: Context): File = File(context.filesDir, "bing").apply { mkdirs() }

    private fun captionsFile(context: Context) = File(dir(context), "captions.json")

    /** Returns true if any new pictures were downloaded. */
    fun refresh(context: Context, prefs: Prefs): Boolean {
        val text = Http.get("https://www.bing.com/HPImageArchive.aspx?format=js&idx=0&n=8&mkt=en-GB")
        val images = JSONObject(text).getJSONArray("images")
        val folder = dir(context)
        val captions = loadCaptions(context)
        var added = false

        for (i in 0 until images.length()) {
            val o = images.getJSONObject(i)
            val start = o.optString("startdate")
            var url = o.optString("url")
            if (start.isEmpty() || url.isEmpty()) continue
            if (url.startsWith("/")) url = "https://www.bing.com$url"
            val file = File(folder, "$start.jpg")
            if (!file.exists()) {
                try {
                    Http.download(url, file)
                    added = true
                } catch (e: Exception) {
                    continue
                }
            }
            captions.put(file.name, o.optString("copyright"))
        }

        // Keep only the newest pictures.
        val files = (folder.listFiles() ?: emptyArray<File>())
            .filter { it.isFile && it.extension == "jpg" }
            .sortedByDescending { it.name }
        files.drop(KEEP).forEach {
            captions.remove(it.name)
            it.delete()
        }

        captionsFile(context).writeText(captions.toString())
        prefs.bingLastFetch = System.currentTimeMillis()
        return added
    }

    fun caption(context: Context, file: File): String? {
        val text = loadCaptions(context).optString(file.name)
        return if (text.isEmpty()) null else text
    }

    private fun loadCaptions(context: Context): JSONObject = try {
        JSONObject(captionsFile(context).readText())
    } catch (e: Exception) {
        JSONObject()
    }
}
