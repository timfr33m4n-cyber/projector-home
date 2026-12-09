package com.projectorhome.launcher

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import android.os.storage.StorageManager
import android.view.ViewGroup
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.roundToInt

val MATCH: Int = ViewGroup.LayoutParams.MATCH_PARENT
val WRAP: Int = ViewGroup.LayoutParams.WRAP_CONTENT
val DIALOG_THEME: Int = android.R.style.Theme_Material_Dialog_Alert

fun Context.dp(value: Int): Int = (value * resources.displayMetrics.density).roundToInt()

object Media {
    val IMAGE_EXT = setOf("jpg", "jpeg", "png", "webp", "bmp", "gif")
    val AUDIO_EXT = setOf("mp3", "m4a", "aac", "ogg", "oga", "opus", "flac", "wav")

    fun permissions(): Array<String> =
        when {
            Build.VERSION.SDK_INT >= 33 ->
                arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_AUDIO)
            Build.VERSION.SDK_INT >= 30 ->
                arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
            // Android 10 and older also need permission to save games into the shared Download folder.
            else ->
                arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE)
        }

    fun hasPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < 23) return true
        return permissions().all { context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }
    }

    fun filesIn(dir: String, extensions: Set<String>): List<File> =
        (File(dir).listFiles() ?: emptyArray<File>())
            .filter { it.isFile && it.extension.lowercase() in extensions }
}

/** Simple blocking web requests. Always call from a background thread. */
object Http {
    private fun open(url: String): HttpURLConnection {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 10000
        c.readTimeout = 20000
        c.instanceFollowRedirects = true
        c.setRequestProperty(
            "User-Agent",
            "Mozilla/5.0 (Linux; Android 11; TV) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Safari/537.36 ProjectorHome/1.7"
        )
        return c
    }

    fun get(url: String): String {
        val c = open(url)
        try {
            if (c.responseCode !in 200..299) throw IOException("HTTP " + c.responseCode)
            return c.inputStream.bufferedReader().use { it.readText() }
        } finally {
            c.disconnect()
        }
    }

    fun download(url: String, dest: File) {
        val c = open(url)
        val temp = File(dest.parentFile, dest.name + ".part")
        try {
            if (c.responseCode !in 200..299) throw IOException("HTTP " + c.responseCode)
            c.inputStream.use { input -> temp.outputStream().use { output -> input.copyTo(output) } }
            if (!temp.renameTo(dest)) throw IOException("Couldn't save " + dest.name)
        } finally {
            c.disconnect()
            if (temp.exists()) temp.delete()
        }
    }
}

/** Finds internal storage plus any USB sticks or SD cards. */
object StorageRoots {
    fun list(context: Context): List<File> {
        val found = LinkedHashMap<String, File>()
        fun add(file: File?) {
            if (file != null && file.exists()) found[file.absolutePath] = file
        }

        add(Environment.getExternalStorageDirectory())
        if (Build.VERSION.SDK_INT >= 30) {
            val sm = context.getSystemService(StorageManager::class.java)
            sm?.storageVolumes?.forEach { add(it.directory) }
        }
        context.getExternalFilesDirs(null).filterNotNull().forEach { f ->
            val path = f.absolutePath
            val i = path.indexOf("/Android/data/")
            if (i > 0) add(File(path.substring(0, i)))
        }
        File("/storage").listFiles()?.forEach {
            if (it.isDirectory && it.name != "self" && it.name != "emulated") add(it)
        }
        return found.values.toList()
    }

    fun label(root: File): String =
        if (root.absolutePath == Environment.getExternalStorageDirectory().absolutePath) {
            "Internal storage"
        } else {
            "USB / SD card  (${root.name})"
        }
}
