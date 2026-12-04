package com.projectorhome.launcher

import android.content.Context
import android.os.Environment

class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var wallpaperDir: String
        get() = sp.getString("wallpaperDir", null)
            ?: Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES).absolutePath
        set(value) { sp.edit().putString("wallpaperDir", value).apply() }

    var musicDir: String
        get() = sp.getString("musicDir", null)
            ?: Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC).absolutePath
        set(value) { sp.edit().putString("musicDir", value).apply() }

    /** Seconds between pictures. 0 means show one random picture and never change it. */
    var slideSeconds: Int
        get() = sp.getInt("slideSeconds", 60)
        set(value) { sp.edit().putInt("slideSeconds", value).apply() }

    var musicEnabled: Boolean
        get() = sp.getBoolean("musicEnabled", true)
        set(value) { sp.edit().putBoolean("musicEnabled", value).apply() }

    var musicShuffle: Boolean
        get() = sp.getBoolean("musicShuffle", true)
        set(value) { sp.edit().putBoolean("musicShuffle", value).apply() }

    var musicVolume: Int
        get() = sp.getInt("musicVolume", 60)
        set(value) { sp.edit().putInt("musicVolume", value).apply() }

    var showClock: Boolean
        get() = sp.getBoolean("showClock", true)
        set(value) { sp.edit().putBoolean("showClock", value).apply() }

    var favourites: List<String>
        get() = (sp.getString("favourites", "") ?: "").split("|").filter { it.isNotEmpty() }
        set(value) { sp.edit().putString("favourites", value.joinToString("|")).apply() }

    var hidden: Set<String>
        get() = (sp.getString("hidden", "") ?: "").split("|").filter { it.isNotEmpty() }.toSet()
        set(value) { sp.edit().putString("hidden", value.joinToString("|")).apply() }
}
