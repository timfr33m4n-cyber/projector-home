package com.projectorhome.launcher

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.URLDecoder
import java.net.URLEncoder

/** One magazine issue on archive.org. */
class Magazine(val id: String, val title: String, val date: String, val pages: Int) {

    fun toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("title", title)
        .put("date", date)
        .put("pages", pages)

    companion object {
        fun fromJson(o: JSONObject) = Magazine(o.optString("id"), o.optString("title"), o.optString("date"), o.optInt("pages"))
    }
}

/** Thrown with a friendly message when an item can't be shown. */
class MagazineUnavailable(message: String) : Exception(message)

/** archive.org's free, open services: item details, search, covers and page images. */
object Archive {

    private fun enc(text: String): String = URLEncoder.encode(text, "UTF-8").replace("+", "%20")

    fun coverUrl(id: String): String = "https://archive.org/services/img/" + enc(id)

    /** Page images by zero-based index, at roughly the requested width. */
    fun pageUrl(id: String, index: Int, width: Int): String =
        "https://archive.org/download/" + enc(id) + "/page/n" + index + "_w" + width + ".jpg"

    /** Pulls the item name out of any archive.org link, or accepts a bare item name. */
    fun idFromLink(link: String): String? {
        val text = link.trim()
        val match = Regex("archive\\.org/(?:details|embed|stream|download)/([^/?#\\s]+)").find(text)
        val raw = match?.groupValues?.get(1) ?: text
        val id = try {
            URLDecoder.decode(raw, "UTF-8").trim()
        } catch (e: Exception) {
            raw
        }
        return if (id.matches(Regex("[A-Za-z0-9._-]+"))) id else null
    }

    private fun field(meta: JSONObject, key: String): String {
        val value = meta.opt(key) ?: return ""
        if (value is JSONArray) return if (value.length() > 0) value.optString(0) else ""
        return value.toString()
    }

    /** Looks up an issue's title, date and page count. */
    fun lookup(id: String): Magazine {
        val json = JSONObject(Http.get("https://archive.org/metadata/" + enc(id)))
        val meta = json.optJSONObject("metadata")
            ?: throw MagazineUnavailable("Couldn't find that item on archive.org")
        if (field(meta, "access-restricted-item") == "true") {
            throw MagazineUnavailable("That item is borrow-only on archive.org, so it can't be shown here")
        }
        if (field(meta, "mediatype") != "texts") {
            throw MagazineUnavailable("That item isn't a magazine or book")
        }
        val title = field(meta, "title").ifEmpty { id }
        val date = field(meta, "date")
        var pages = field(meta, "imagecount").toIntOrNull() ?: 0
        if (pages <= 0) pages = countPages(json, id)
        if (pages <= 0) throw MagazineUnavailable("Couldn't find any pages in that item")
        return Magazine(id, title, date, pages)
    }

    private fun countPages(json: JSONObject, id: String): Int {
        val files = json.optJSONArray("files") ?: return 0
        var pageNumbers: String? = null
        var scandata: String? = null
        for (i in 0 until files.length()) {
            val name = files.getJSONObject(i).optString("name")
            if (name.endsWith("_page_numbers.json")) pageNumbers = name
            if (name.endsWith("_scandata.xml")) scandata = name
        }
        try {
            if (pageNumbers != null) {
                val data = JSONObject(Http.get("https://archive.org/download/" + enc(id) + "/" + enc(pageNumbers)))
                val pages = data.optJSONArray("pages")
                if (pages != null && pages.length() > 0) return pages.length()
            }
            if (scandata != null) {
                val xml = Http.get("https://archive.org/download/" + enc(id) + "/" + enc(scandata))
                // Count the scanned pages, leaving out any marked as not for display.
                val blocks = xml.split("<page ").drop(1)
                return blocks.count { !it.substringBefore("</page>").contains("<addToAccessFormats>false") }
            }
        } catch (e: Exception) {
            // Fall through.
        }
        return 0
    }

    /** Searches archive.org for readable magazines and books. */
    fun search(query: String): List<Magazine> {
        val q = "(" + query + ") AND mediatype:texts AND NOT collection:inlibrary AND NOT collection:printdisabled"
        val url = "https://archive.org/advancedsearch.php?q=" + URLEncoder.encode(q, "UTF-8") +
            "&fl%5B%5D=identifier&fl%5B%5D=title&fl%5B%5D=date&fl%5B%5D=imagecount" +
            "&rows=60&page=1&output=json"
        val docs = JSONObject(Http.get(url)).getJSONObject("response").getJSONArray("docs")
        val out = ArrayList<Magazine>()
        for (i in 0 until docs.length()) {
            val d = docs.getJSONObject(i)
            val id = d.optString("identifier")
            if (id.isEmpty()) continue
            val date = field(d, "date").take(10)
            out.add(Magazine(id, field(d, "title").ifEmpty { id }, date, field(d, "imagecount").toIntOrNull() ?: 0))
        }
        return out
    }
}

/** The library of saved magazines, plus the page you got to in each. */
class MagazineStore(context: Context) {
    private val sp = context.getSharedPreferences("magazines", Context.MODE_PRIVATE)

    fun all(): List<Magazine> = try {
        val arr = JSONArray(sp.getString("list", "[]") ?: "[]")
        val list = ArrayList<Magazine>()
        for (i in 0 until arr.length()) list.add(Magazine.fromJson(arr.getJSONObject(i)))
        list
    } catch (e: Exception) {
        emptyList()
    }

    /** Newest additions go first. */
    fun add(magazine: Magazine) {
        save(listOf(magazine) + all().filter { it.id != magazine.id })
    }

    fun remove(id: String) {
        save(all().filter { it.id != id })
        sp.edit().remove("spread_$id").apply()
    }

    private fun save(list: List<Magazine>) {
        val arr = JSONArray()
        list.forEach { arr.put(it.toJson()) }
        sp.edit().putString("list", arr.toString()).apply()
    }

    fun lastSpread(id: String): Int = sp.getInt("spread_$id", 0)

    fun setLastSpread(id: String, spread: Int) {
        sp.edit().putInt("spread_$id", spread).apply()
    }
}

/** Downloads pictures once into a cache folder, then decodes them at a sensible size. */
object PageImages {
    private const val CACHE_LIMIT = 300L * 1024 * 1024

    private fun folder(context: Context): File = File(context.cacheDir, "magazines").apply { mkdirs() }

    fun load(context: Context, url: String, maxWidth: Int, lowMemory: Boolean): Bitmap? = try {
        val file = File(folder(context), Integer.toHexString(url.hashCode()) + "-" + url.length + ".jpg")
        if (!file.exists() || file.length() == 0L) Http.download(url, file)
        file.setLastModified(System.currentTimeMillis())
        decode(file, maxWidth, lowMemory)
    } catch (e: Exception) {
        null
    }

    private fun decode(file: File, maxWidth: Int, lowMemory: Boolean): Bitmap? {
        val bounds = BitmapFactory.Options()
        bounds.inJustDecodeBounds = true
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0) return null
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= maxWidth) sample *= 2
        val options = BitmapFactory.Options()
        options.inSampleSize = sample
        if (lowMemory) options.inPreferredConfig = Bitmap.Config.RGB_565
        return try {
            BitmapFactory.decodeFile(file.absolutePath, options)
        } catch (e: OutOfMemoryError) {
            null
        }
    }

    /** Keeps the cache under 300 MB by deleting the pages read longest ago. */
    fun trim(context: Context) {
        val files = (folder(context).listFiles() ?: emptyArray<File>()).sortedBy { it.lastModified() }
        var total = files.sumOf { it.length() }
        for (f in files) {
            if (total <= CACHE_LIMIT) break
            total -= f.length()
            f.delete()
        }
    }
}
