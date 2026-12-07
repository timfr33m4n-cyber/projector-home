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
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Environment
import android.provider.Settings
import java.io.File
import java.net.URLEncoder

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
    val caseColour: Int
)

object Retro {

    val SPECTRUM = RetroSystem(
        "spectrum", "ZX Spectrum 128K", "Spectrum", "fuse_libretro_android.so",
        setOf("tap", "tzx", "z80", "sna", "szx", "dsk", "trd", "scl", "rzx"),
        "Sinclair - ZX Spectrum", 0xFFE53935.toInt(), 0xFF111111.toInt()
    )

    val C16 = RetroSystem(
        "c16", "Commodore 16 / Plus/4", "C16", "vice_xplus4_libretro_android.so",
        setOf("prg", "tap", "d64", "t64", "crt", "p00"),
        "Commodore - Plus-4", 0xFF42A5F5.toInt(), 0xFF2B3238.toInt()
    )

    val ALL = listOf(SPECTRUM, C16)

    val ART_EXTENSIONS = setOf("png", "jpg", "jpeg", "webp")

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

/** Finds a cassette inlay picture for a game. */
object GameArt {

    private const val MISS_RETRY_MS = 7L * 24 * 60 * 60 * 1000

    private fun enc(text: String): String = URLEncoder.encode(text, "UTF-8").replace("+", "%20")

    /** libretro's naming rule: these characters become underscores. */
    private fun libretroName(name: String): String = name.replace(Regex("[&*/:`<>?\\\\|\"]"), "_")

    /** Call from a background thread. */
    fun load(context: Context, system: RetroSystem, game: File, maxWidth: Int): Bitmap? {
        // 1. A picture uploaded alongside the game with the same name.
        for (ext in Retro.ART_EXTENSIONS) {
            val own = File(game.parentFile, game.nameWithoutExtension + "." + ext)
            if (own.exists()) return decode(own, maxWidth)
        }
        // 2. libretro's free box-art collection, then title screens (cached on the projector).
        val cache = File(context.cacheDir, "art/" + system.id).apply { mkdirs() }
        val key = Integer.toHexString(game.name.hashCode())
        val cached = File(cache, "$key.png")
        if (cached.exists() && cached.length() > 0) return decode(cached, maxWidth)
        val miss = File(cache, "$key.miss")
        if (miss.exists() && System.currentTimeMillis() - miss.lastModified() < MISS_RETRY_MS) return null

        val names = linkedSetOf(
            game.nameWithoutExtension,
            game.nameWithoutExtension.replace('_', ' '),
            Retro.displayName(game)
        ).map { libretroName(it) }
        for (type in listOf("Named_Boxarts", "Named_Titles")) {
            for (name in names) {
                val url = "https://thumbnails.libretro.com/" + enc(system.artCollection) + "/" + type + "/" + enc(name) + ".png"
                try {
                    Http.download(url, cached)
                    val bitmap = decode(cached, maxWidth)
                    if (bitmap != null) return bitmap
                } catch (e: Exception) {
                    // Not in the collection under this name; try the next.
                }
            }
        }
        try {
            miss.writeText("")
        } catch (e: Exception) {
            // Ignore.
        }
        return null
    }

    private fun decode(file: File, maxWidth: Int): Bitmap? {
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

    /** A neat inlay in the machine's style, for games with no picture. */
    fun generated(system: RetroSystem, title: String, width: Int, height: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val c = Canvas(bitmap)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val w = width.toFloat()
        val h = height.toFloat()
        if (system.id == "spectrum") {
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
            p.color = Color.WHITE
        } else {
            p.shader = LinearGradient(0f, 0f, 0f, h, 0xFF546E7A.toInt(), 0xFF1C2529.toInt(), Shader.TileMode.CLAMP)
            c.drawRect(0f, 0f, w, h, p)
            p.shader = null
            p.color = 0xFF42A5F5.toInt()
            c.drawRect(0f, h * 0.06f, w, h * 0.09f, p)
            p.color = 0xFFFFA726.toInt()
            c.drawRect(0f, h * 0.10f, w, h * 0.12f, p)
            p.color = Color.WHITE
        }
        // Title, word-wrapped
        p.typeface = Typeface.DEFAULT_BOLD
        p.textSize = w * 0.12f
        p.textAlign = Paint.Align.LEFT
        var y = h * 0.28f
        for (line in wrap(title, p, w * 0.84f).take(5)) {
            c.drawText(line, w * 0.08f, y, p)
            y += p.textSize * 1.2f
        }
        p.typeface = Typeface.DEFAULT
        p.textSize = w * 0.06f
        p.alpha = 180
        c.drawText(system.name, w * 0.08f, h * 0.93f, p)
        return bitmap
    }

    /** The spine label: machine colour with the title running down it. */
    fun spine(system: RetroSystem, title: String, height: Int): Bitmap {
        val width = (height * 0.17f).toInt().coerceAtLeast(8)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val c = Canvas(bitmap)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        c.drawColor(if (system.id == "spectrum") 0xFF0A0A0A.toInt() else 0xFF37474F.toInt())
        p.color = system.accent
        c.drawRect(0f, height * 0.88f, width.toFloat(), height.toFloat(), p)
        p.color = Color.WHITE
        p.typeface = Typeface.DEFAULT_BOLD
        p.textSize = width * 0.42f
        c.save()
        c.rotate(90f)
        val text = if (title.length > 28) title.take(27) + "…" else title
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
