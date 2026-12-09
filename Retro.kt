package com.projectorhome.launcher

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Environment
import android.provider.Settings
import org.json.JSONObject
import java.io.File
import java.net.URLDecoder
import java.net.URLEncoder
import kotlin.math.abs

/** The kind of box a machine's games came in. */
enum class CaseStyle { TAPE, CLAMSHELL, CARDBOARD }

/** One emulated machine. */
class RetroSystem(
    val id: String,
    val name: String,
    val folderName: String,
    /** The RetroArch emulator ("core") file. */
    val core: String,
    val gameExtensions: Set<String>,
    /** Folder name in libretro's free box-art collection. */
    val artCollection: String,
    val accent: Int,
    val style: CaseStyle,
    /** Width ÷ height of the front of the box. */
    val caseAspect: Float,
    /** Depth ÷ height of the box. */
    val caseDepth: Float
)

object Retro {

    val SPECTRUM = RetroSystem(
        "spectrum", "ZX Spectrum 128K", "Spectrum", "fuse_libretro_android.so",
        setOf("tap", "tzx", "z80", "sna", "szx", "dsk", "trd", "scl", "rzx"),
        "Sinclair - ZX Spectrum", 0xFFE53935.toInt(), CaseStyle.TAPE, 0.64f, 0.17f
    )

    val C16 = RetroSystem(
        "c16", "Commodore 16 / Plus/4", "C16", "vice_xplus4_libretro_android.so",
        setOf("prg", "tap", "d64", "t64", "crt", "p00"),
        "Commodore - Plus-4", 0xFF42A5F5.toInt(), CaseStyle.TAPE, 0.64f, 0.17f
    )

    val MEGADRIVE = RetroSystem(
        "megadrive", "Sega Mega Drive", "MegaDrive", "genesis_plus_gx_libretro_android.so",
        setOf("md", "bin", "gen", "smd", "zip"),
        "Sega - Mega Drive - Genesis", 0xFFE53935.toInt(), CaseStyle.CLAMSHELL, 0.71f, 0.085f
    )

    val SNES = RetroSystem(
        "snes", "Super Nintendo", "SNES", "snes9x_libretro_android.so",
        setOf("sfc", "smc", "zip"),
        "Nintendo - Super Nintendo Entertainment System", 0xFF7E57C2.toInt(), CaseStyle.CARDBOARD, 1.40f, 0.22f
    )

    val ALL = listOf(SPECTRUM, C16, MEGADRIVE, SNES)

    val ART_EXTENSIONS = setOf("png", "jpg", "jpeg", "webp", "gif")

    private val RETROARCH_PACKAGES = listOf("com.retroarch.ra32", "com.retroarch.aarch64", "com.retroarch")

    fun byId(id: String?): RetroSystem? = ALL.firstOrNull { it.id == id }

    /**
     * Games live in Download/ProjectorHome/Games/<machine>, a shared folder that
     * RetroArch can read (the app's private folders are hidden from other apps).
     */
    fun folder(system: RetroSystem): File {
        val base = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        return File(base, "ProjectorHome/Games/" + system.folderName).apply { mkdirs() }
    }

    fun games(system: RetroSystem): List<File> =
        (folder(system).listFiles() ?: emptyArray<File>())
            .filter { it.isFile && it.extension.lowercase() in system.gameExtensions }
            .sortedBy { displayName(it).lowercase() }

    /** "Manic_Miner (1983)(Bug-Byte).tzx" becomes "Manic Miner". */
    fun displayName(file: File): String {
        val base = file.nameWithoutExtension
        val clean = base.replace('_', ' ')
            .replace(Regex("\\s*[(\\[][^)\\]]*[)\\]]"), "")
            .trim()
        return clean.ifEmpty { base }
    }

    fun retroArchPackage(context: Context): String? = RETROARCH_PACKAGES.firstOrNull { pkg ->
        try {
            context.packageManager.getPackageInfo(pkg, 0)
            true
        } catch (e: PackageManager.NameNotFoundException) {
            false
        }
    }

    /** Opens the game straight into RetroArch with the right emulator. Returns an error message, or null. */
    fun launch(context: Context, system: RetroSystem, game: File): String? {
        val pkg = retroArchPackage(context)
            ?: return "RetroArch isn't installed. Open Setup & tips in Retro Games for how to install it."
        val dataDir = try {
            context.packageManager.getApplicationInfo(pkg, 0).dataDir
        } catch (e: Exception) {
            "/data/data/$pkg"
        }
        val storage = Environment.getExternalStorageDirectory().absolutePath
        val intent = Intent(Intent.ACTION_MAIN)
        intent.setClassName(pkg, "com.retroarch.browser.retroactivity.RetroActivityFuture")
        intent.putExtra("ROM", game.absolutePath)
        intent.putExtra("LIBRETRO", dataDir + "/cores/" + system.core)
        intent.putExtra("CONFIGFILE", storage + "/Android/data/" + pkg + "/files/retroarch.cfg")
        intent.putExtra("DATADIR", dataDir)
        intent.putExtra("SDCARD", storage)
        val ime = Settings.Secure.getString(context.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
        if (ime != null) intent.putExtra("IME", ime)
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        return try {
            context.startActivity(intent)
            null
        } catch (e: Exception) {
            "Couldn't start RetroArch: " + (e.message ?: "unknown error")
        }
    }
}

/** A possible cover picture, with one or more addresses to try. Lower priority = better. */
class CoverCandidate(val label: String, val urls: List<String>, val priority: Int)

/** Where covers come from: ZXInfo (Spectrum) and libretro's collections (all machines). */
object CoverSources {

    private const val INDEX_MAX_AGE_MS = 14L * 24 * 60 * 60 * 1000
    private val indexes = HashMap<String, Map<String, List<String>>>()

    private fun enc(text: String): String = URLEncoder.encode(text, "UTF-8").replace("+", "%20")

    private fun encPath(path: String): String = path.split("/").joinToString("/") { if (it.isEmpty()) it else enc(it) }

    /** Loose form of a title for matching: "Sonic_The Hedgehog (USA, Europe)" → "sonicthehedgehog". */
    fun normalize(text: String): String {
        var t = text.lowercase().replace('_', ' ')
        t = t.replace(Regex("[(\\[][^)\\]]*[)\\]]"), " ").trim()
        if (t.endsWith(", the")) t = "the " + t.dropLast(5)
        t = t.replace("&", " and ")
        return t.replace(Regex("[^a-z0-9]"), "")
    }

    // ---------- libretro ----------

    /** The list of picture names in one libretro folder, grouped by loose title. Cached for two weeks. */
    @Synchronized
    private fun index(context: Context, collection: String, type: String): Map<String, List<String>>? {
        val key = "$collection/$type"
        indexes[key]?.let { return it }
        val file = File(context.cacheDir, "art/index-" + Integer.toHexString(key.hashCode()) + ".txt")
        val names: List<String> =
            if (file.exists() && System.currentTimeMillis() - file.lastModified() < INDEX_MAX_AGE_MS) {
                file.readLines()
            } else {
                val html = try {
                    Http.get("https://thumbnails.libretro.com/" + enc(collection) + "/" + type + "/")
                } catch (e: Exception) {
                    return null
                }
                val list = Regex("href=\"([^\"?/]+\\.png)\"").findAll(html)
                    .map { URLDecoder.decode(it.groupValues[1].replace("+", "%2B"), "UTF-8") }
                    .toList()
                file.parentFile?.mkdirs()
                file.writeText(list.joinToString("\n"))
                list
            }
        val map = names.filter { it.isNotBlank() }.groupBy { normalize(it.removeSuffix(".png")) }
        indexes[key] = map
        return map
    }

    /** UK and European boxes first, to match PAL-era covers. */
    private fun regionRank(name: String): Int {
        val l = name.lowercase()
        return when {
            l.contains("(uk") || l.contains(", uk") -> 0
            l.contains("europe") -> 1
            l.contains("world") -> 2
            l.contains("usa") -> 3
            else -> 4
        }
    }

    private fun libretro(context: Context, system: RetroSystem, title: String, type: String, max: Int, priority: Int): List<CoverCandidate> {
        val map = index(context, system.artCollection, type) ?: return emptyList()
        val want = normalize(title)
        if (want.length < 2) return emptyList()
        var names: List<String> = map[want] ?: emptyList()
        if (names.isEmpty() && want.length >= 6) {
            names = map.entries
                .filter { (k, _) -> k.length >= 6 && (k.startsWith(want) || want.startsWith(k)) }
                .sortedBy { abs(it.key.length - want.length) }
                .take(3)
                .flatMap { it.value }
        }
        val label = if (type == "Named_Boxarts") "Box art" else "Title screen"
        return names.sortedBy { regionRank(it) }.take(max).map { n ->
            CoverCandidate(
                label + ": " + n.removeSuffix(".png"),
                listOf("https://thumbnails.libretro.com/" + enc(system.artCollection) + "/" + type + "/" + enc(n)),
                priority
            )
        }
    }

    // ---------- ZXInfo (Spectrum) ----------

    private fun zxUrls(path: String): List<String> {
        if (path.startsWith("http")) return listOf(path)
        val p = encPath(path)
        val bases = if (path.startsWith("/zxscreens")) {
            listOf("https://zxinfo.dk/media", "https://spectrumcomputing.co.uk")
        } else {
            listOf("https://spectrumcomputing.co.uk", "https://zxinfo.dk/media", "https://worldofspectrum.org")
        }
        return bases.map { it + p }
    }

    private fun zxInfo(title: String): List<CoverCandidate> {
        val url = "https://api.zxinfo.dk/v3/search?query=" + enc(title) + "&mode=compact&size=5&machinetype=ZXSPECTRUM"
        val hits = JSONObject(Http.get(url)).optJSONObject("hits")?.optJSONArray("hits") ?: return emptyList()
        if (hits.length() == 0) return emptyList()
        val want = normalize(title)
        var best: JSONObject = hits.getJSONObject(0)
        for (i in 0 until hits.length()) {
            val h = hits.getJSONObject(i)
            if (normalize(h.optJSONObject("_source")?.optString("title") ?: "") == want) {
                best = h
                break
            }
        }
        val source = best.optJSONObject("_source") ?: return emptyList()
        val name = source.optString("title")
        val out = ArrayList<CoverCandidate>()
        val extras = source.optJSONArray("additionalDownloads")
        if (extras != null) {
            for (i in 0 until extras.length()) {
                val d = extras.getJSONObject(i)
                val path = d.optString("path")
                val ext = path.substringAfterLast('.', "").lowercase()
                if (d.optString("type") == "Inlay - Front" && ext in setOf("jpg", "jpeg", "png", "gif") && out.size < 4) {
                    out.add(CoverCandidate("Cassette inlay: $name", zxUrls(path), 0))
                }
            }
        }
        val screens = source.optJSONArray("screens")
        if (screens != null) {
            for (i in 0 until screens.length()) {
                val s = screens.getJSONObject(i)
                val path = s.optString("url")
                if (s.optString("type") == "Loading screen" && path.isNotEmpty()) {
                    out.add(CoverCandidate("Loading screen: $name", zxUrls(path), 2))
                    break
                }
            }
        }
        return out
    }

    // ---------- Together ----------

    /** Every cover found online for a game, best first. Call from a background thread. */
    fun all(context: Context, system: RetroSystem, title: String): List<CoverCandidate> {
        val list = ArrayList<CoverCandidate>()
        if (system.id == "spectrum") {
            try {
                list.addAll(zxInfo(title))
            } catch (e: Exception) {
                // ZXInfo unavailable; carry on with libretro.
            }
        }
        try {
            list.addAll(libretro(context, system, title, "Named_Boxarts", 3, 1))
        } catch (e: Exception) {
            // Not available.
        }
        try {
            list.addAll(libretro(context, system, title, "Named_Titles", 1, 3))
        } catch (e: Exception) {
            // Not available.
        }
        return list.sortedBy { it.priority }
    }

    fun download(candidate: CoverCandidate, dest: File): Boolean {
        for (u in candidate.urls) {
            try {
                Http.download(u, dest)
                if (dest.length() > 0) return true
            } catch (e: Exception) {
                // Try the next address.
            }
        }
        return false
    }
}

/** Finds and makes cover pictures for games. */
object GameArt {

    private const val MISS_RETRY_MS = 3L * 24 * 60 * 60 * 1000
    private const val ART_VERSION = 2

    /** Clears old "no cover found" results from before covers were improved. */
    fun resetIfOld(context: Context) {
        val prefs = context.getSharedPreferences("retro", Context.MODE_PRIVATE)
        if (prefs.getInt("art_version", 0) < ART_VERSION) {
            File(context.cacheDir, "art").deleteRecursively()
            prefs.edit().putInt("art_version", ART_VERSION).apply()
        }
    }

    /** A cover you uploaded or chose, stored next to the game. */
    fun ownArt(game: File): File? {
        for (ext in Retro.ART_EXTENSIONS) {
            val f = File(game.parentFile, game.nameWithoutExtension + "." + ext)
            if (f.exists()) return f
        }
        return null
    }

    fun removeOwn(context: Context, system: RetroSystem, game: File) {
        for (ext in Retro.ART_EXTENSIONS) File(game.parentFile, game.nameWithoutExtension + "." + ext).delete()
        clearCache(context, system, game)
    }

    private fun cacheFolder(context: Context, system: RetroSystem) = File(context.cacheDir, "art/" + system.id).apply { mkdirs() }

    private fun key(game: File) = Integer.toHexString(game.name.hashCode())

    private fun clearCache(context: Context, system: RetroSystem, game: File) {
        val folder = cacheFolder(context, system)
        File(folder, key(game) + ".img").delete()
        File(folder, key(game) + ".miss").delete()
    }

    /** Saves a chosen cover next to the game, so it's always used. */
    fun applyChoice(context: Context, system: RetroSystem, game: File, preview: File, candidate: CoverCandidate) {
        val ext = candidate.urls.firstOrNull()?.substringAfterLast('.', "jpg")?.lowercase()
            ?.takeIf { it in Retro.ART_EXTENSIONS } ?: "jpg"
        for (e in Retro.ART_EXTENSIONS) File(game.parentFile, game.nameWithoutExtension + "." + e).delete()
        preview.copyTo(File(game.parentFile, game.nameWithoutExtension + "." + ext), overwrite = true)
        clearCache(context, system, game)
    }

    /** The cover for a game: your own, else the best one found online, else null. Background thread only. */
    fun load(context: Context, system: RetroSystem, game: File, maxWidth: Int): Bitmap? {
        val own = ownArt(game)
        if (own != null) return decode(own, maxWidth)

        val folder = cacheFolder(context, system)
        val cached = File(folder, key(game) + ".img")
        if (cached.exists() && cached.length() > 0) return decode(cached, maxWidth)
        val miss = File(folder, key(game) + ".miss")
        if (miss.exists() && System.currentTimeMillis() - miss.lastModified() < MISS_RETRY_MS) return null

        for (candidate in CoverSources.all(context, system, Retro.displayName(game))) {
            if (CoverSources.download(candidate, cached)) {
                val bitmap = decode(cached, maxWidth)
                if (bitmap != null) return bitmap
                cached.delete()
            }
        }
        try {
            miss.writeText("")
        } catch (e: Exception) {
            // Ignore.
        }
        return null
    }

    fun decode(file: File, maxWidth: Int): Bitmap? {
        val bounds = BitmapFactory.Options()
        bounds.inJustDecodeBounds = true
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0) return null
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= maxWidth) sample *= 2
        val options = BitmapFactory.Options()
        options.inSampleSize = sample
        return try {
            BitmapFactory.decodeFile(file.absolutePath, options)
        } catch (e: OutOfMemoryError) {
            null
        }
    }

    /** A smart cover in the machine's style, for games with no picture. */
    fun generated(system: RetroSystem, title: String, width: Int): Bitmap {
        val height = (width / system.caseAspect).toInt().coerceAtLeast(16)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val c = Canvas(bitmap)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val w = width.toFloat()
        val h = height.toFloat()
        var titleTop = h * 0.28f
        var textColour = Color.WHITE
        when (system.id) {
            "spectrum" -> {
                c.drawColor(0xFF0A0A0A.toInt())
                val stripes = intArrayOf(0xFFE53935.toInt(), 0xFFFDD835.toInt(), 0xFF43A047.toInt(), 0xFF00ACC1.toInt())
                val sw = w * 0.07f
                for (i in stripes.indices) {
                    val path = Path()
                    val x = w * 0.55f + i * sw
                    path.moveTo(x, h)
                    path.lineTo(x + sw, h)
                    path.lineTo(x + sw + h * 0.35f, h * 0.65f)
                    path.lineTo(x + h * 0.35f, h * 0.65f)
                    path.close()
                    p.color = stripes[i]
                    c.drawPath(path, p)
                }
            }
            "c16" -> {
                p.shader = LinearGradient(0f, 0f, 0f, h, 0xFF546E7A.toInt(), 0xFF1C2529.toInt(), Shader.TileMode.CLAMP)
                c.drawRect(0f, 0f, w, h, p)
                p.shader = null
                p.color = 0xFF42A5F5.toInt()
                c.drawRect(0f, h * 0.06f, w, h * 0.09f, p)
                p.color = 0xFFFFA726.toInt()
                c.drawRect(0f, h * 0.10f, w, h * 0.12f, p)
                // A little sketch of the computer at the bottom
                MachineArt.c16(c, RectF(w * 0.1f, h * 0.66f, w * 0.9f, h * 0.88f))
            }
            "megadrive" -> {
                c.drawColor(0xFF0B0B0B.toInt())
                // The classic grid band across the top
                p.color = 0xFF1F1F1F.toInt()
                c.drawRect(0f, 0f, w, h * 0.16f, p)
                p.color = 0xFF3A3A3A.toInt()
                var x = 0f
                while (x < w) {
                    c.drawRect(x, 0f, x + 2f, h * 0.16f, p)
                    x += w * 0.04f
                }
                var y = 0f
                while (y < h * 0.16f) {
                    c.drawRect(0f, y, w, y + 2f, p)
                    y += h * 0.03f
                }
                p.color = 0xFFE53935.toInt()
                c.drawRect(0f, h * 0.16f, w, h * 0.18f, p)
                titleTop = h * 0.32f
            }
            "snes" -> {
                c.drawColor(0xFFF2F2F4.toInt())
                p.color = 0xFF7E57C2.toInt()
                c.drawRect(0f, 0f, w * 0.05f, h, p)
                p.color = 0xFFBDBDBD.toInt()
                c.drawRect(w * 0.05f, h * 0.84f, w, h * 0.86f, p)
                textColour = 0xFF212121.toInt()
                titleTop = h * 0.30f
                MachineArt.snesPad(c, RectF(w * 0.58f, h * 0.48f, w * 0.95f, h * 0.80f))
            }
        }
        // Title, word-wrapped
        p.color = textColour
        p.typeface = Typeface.DEFAULT_BOLD
        p.textSize = (if (system.caseAspect > 1f) h else w) * 0.11f
        p.textAlign = Paint.Align.LEFT
        val left = if (system.id == "snes") w * 0.10f else w * 0.08f
        val maxText = if (system.id == "snes") w * 0.46f else w * 0.84f
        var y = titleTop
        for (line in wrap(title, p, maxText).take(4)) {
            c.drawText(line, left, y, p)
            y += p.textSize * 1.2f
        }
        p.typeface = Typeface.DEFAULT
        p.textSize = (if (system.caseAspect > 1f) h else w) * 0.055f
        p.alpha = 180
        c.drawText(system.name, left, h * 0.95f, p)
        return bitmap
    }

    /** The spine label: the machine's colours with the title running along it. */
    fun spine(system: RetroSystem, title: String, height: Int): Bitmap {
        val width = (height * system.caseDepth).toInt().coerceAtLeast(10)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val c = Canvas(bitmap)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val background = when (system.id) {
            "spectrum" -> 0xFF0A0A0A.toInt()
            "c16" -> 0xFF37474F.toInt()
            "megadrive" -> 0xFF0B0B0B.toInt()
            else -> 0xFFE8E8EC.toInt()
        }
        c.drawColor(background)
        p.color = system.accent
        c.drawRect(0f, height * 0.88f, width.toFloat(), height.toFloat(), p)
        p.color = if (system.id == "snes") 0xFF212121.toInt() else Color.WHITE
        p.typeface = Typeface.DEFAULT_BOLD
        p.textSize = (width * 0.42f).coerceAtMost(height * 0.05f)
        c.save()
        c.rotate(90f)
        val text = if (title.length > 32) title.take(31) + "…" else title
        c.drawText(text, height * 0.05f, -width * 0.34f, p)
        c.restore()
        return bitmap
    }

    private fun wrap(text: String, p: Paint, maxWidth: Float): List<String> {
        val lines = ArrayList<String>()
        var line = ""
        for (word in text.split(" ")) {
            val candidate = if (line.isEmpty()) word else "$line $word"
            if (p.measureText(candidate) <= maxWidth || line.isEmpty()) {
                line = candidate
            } else {
                lines.add(line)
                line = word
            }
        }
        if (line.isNotEmpty()) lines.add(line)
        return lines
    }
}
