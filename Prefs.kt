package com.projectorhome.launcher

import android.content.Context
import android.os.Environment
import org.json.JSONArray
import org.json.JSONObject

class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    private fun str(key: String, default: String): String = sp.getString(key, default) ?: default
    private fun putStr(key: String, value: String) { sp.edit().putString(key, value).apply() }

    // ---------- Pictures ----------

    /** "folder", "uploads" or "bing" */
    var pictureSource: String
        get() = str("pictureSource", "folder")
        set(value) = putStr("pictureSource", value)

    var wallpaperDir: String
        get() = sp.getString("wallpaperDir", null)
            ?: Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES).absolutePath
        set(value) = putStr("wallpaperDir", value)

    /** Seconds between pictures. 0 means show one random picture and never change it. */
    var slideSeconds: Int
        get() = sp.getInt("slideSeconds", 60)
        set(value) { sp.edit().putInt("slideSeconds", value).apply() }

    var showCaptions: Boolean
        get() = sp.getBoolean("showCaptions", true)
        set(value) { sp.edit().putBoolean("showCaptions", value).apply() }

    var bingLastFetch: Long
        get() = sp.getLong("bingLastFetch", 0L)
        set(value) { sp.edit().putLong("bingLastFetch", value).apply() }

    // ---------- Music ----------

    var musicEnabled: Boolean
        get() = sp.getBoolean("musicEnabled", true)
        set(value) { sp.edit().putBoolean("musicEnabled", value).apply() }

    /** "folder" or "uploads" */
    var musicSource: String
        get() = str("musicSource", "folder")
        set(value) = putStr("musicSource", value)

    var musicDir: String
        get() = sp.getString("musicDir", null)
            ?: Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC).absolutePath
        set(value) = putStr("musicDir", value)

    var musicShuffle: Boolean
        get() = sp.getBoolean("musicShuffle", true)
        set(value) { sp.edit().putBoolean("musicShuffle", value).apply() }

    var musicVolume: Int
        get() = sp.getInt("musicVolume", 60)
        set(value) { sp.edit().putInt("musicVolume", value).apply() }

    // ---------- Weather ----------

    var weatherEnabled: Boolean
        get() = sp.getBoolean("weatherEnabled", true)
        set(value) { sp.edit().putBoolean("weatherEnabled", value).apply() }

    val weatherName: String get() = str("weatherName", "")
    val weatherLat: Double get() = str("weatherLat", "").toDoubleOrNull() ?: 0.0
    val weatherLon: Double get() = str("weatherLon", "").toDoubleOrNull() ?: 0.0
    val hasWeatherPlace: Boolean get() = weatherName.isNotEmpty()

    var weatherFahrenheit: Boolean
        get() = sp.getBoolean("weatherFahrenheit", false)
        set(value) { sp.edit().putBoolean("weatherFahrenheit", value).apply() }

    var weatherCache: String
        get() = str("weatherCache", "")
        set(value) = putStr("weatherCache", value)

    var weatherCacheKey: String
        get() = str("weatherCacheKey", "")
        set(value) = putStr("weatherCacheKey", value)

    var weatherCacheTime: Long
        get() = sp.getLong("weatherCacheTime", 0L)
        set(value) { sp.edit().putLong("weatherCacheTime", value).apply() }

    fun weatherKey(): String = "$weatherLat,$weatherLon,$weatherFahrenheit"

    fun setWeatherPlace(place: Place) {
        sp.edit()
            .putString("weatherName", place.label())
            .putString("weatherLat", place.lat.toString())
            .putString("weatherLon", place.lon.toString())
            .putString("weatherCacheKey", "")
            .apply()
    }

    // ---------- Screensaver ----------

    /** Minutes of no button presses before the screensaver starts. 0 = off. */
    var screensaverMinutes: Int
        get() = sp.getInt("screensaverMinutes", 5)
        set(value) { sp.edit().putInt("screensaverMinutes", value).apply() }

    /** "pictures" or "windowswap" */
    var screensaverStyle: String
        get() = str("screensaverStyle", "pictures")
        set(value) = putStr("screensaverStyle", value)

    /** Minutes between automatic new windows in WindowSwap. 0 = off. */
    var windowSwapMinutes: Int
        get() = sp.getInt("windowSwapMinutes", 0)
        set(value) { sp.edit().putInt("windowSwapMinutes", value).apply() }

    /** Sound in the WindowSwap tile (the screensaver is always muted). */
    var windowSwapSound: Boolean
        get() = sp.getBoolean("windowSwapSound", true)
        set(value) { sp.edit().putBoolean("windowSwapSound", value).apply() }

    /** Seconds between automatic page turns in the magazine reader. 0 = off. */
    var magazineAutoTurn: Int
        get() = sp.getInt("magazineAutoTurn", 0)
        set(value) { sp.edit().putInt("magazineAutoTurn", value).apply() }

    // ---------- Home screen ----------

    var showClock: Boolean
        get() = sp.getBoolean("showClock", true)
        set(value) { sp.edit().putBoolean("showClock", value).apply() }

    /** 4 to 8 tiles per row */
    var columns: Int
        get() = sp.getInt("columns", 6).coerceIn(4, 8)
        set(value) { sp.edit().putInt("columns", value).apply() }

    /** 0 = small, 1 = medium, 2 = large */
    var tileSize: Int
        get() = sp.getInt("tileSize", 2).coerceIn(0, 2)
        set(value) { sp.edit().putInt("tileSize", value).apply() }

    var favourites: List<String>
        get() = str("favourites", "").split("|").filter { it.isNotEmpty() }
        set(value) = putStr("favourites", value.joinToString("|"))

    var hidden: Set<String>
        get() = str("hidden", "").split("|").filter { it.isNotEmpty() }.toSet()
        set(value) = putStr("hidden", value.joinToString("|"))

    var customNames: Map<String, String>
        get() = try {
            val o = JSONObject(str("customNames", "{}"))
            o.keys().asSequence().associateWith { o.getString(it) }
        } catch (e: Exception) {
            emptyMap()
        }
        set(value) = putStr("customNames", JSONObject(value).toString())

    // ---------- Radio and visuals ----------

    var radioStations: List<Station>
        get() {
            val saved = str("radioStations", "")
            if (saved.isEmpty()) return Radio.PRESETS
            return try {
                val arr = JSONArray(saved)
                val list = ArrayList<Station>()
                for (i in 0 until arr.length()) list.add(Station.fromJson(arr.getJSONObject(i)))
                list
            } catch (e: Exception) {
                Radio.PRESETS
            }
        }
        set(value) {
            val arr = JSONArray()
            value.forEach { arr.put(it.toJson()) }
            putStr("radioStations", arr.toString())
        }

    var radioIndex: Int
        get() = sp.getInt("radioIndex", 0)
        set(value) { sp.edit().putInt("radioIndex", value).apply() }

    /** 0 Ident, 1 Graphic EQ, 2 Waveform, 3 Tunnel */
    var visMode: Int
        get() = sp.getInt("visMode", 0)
        set(value) { sp.edit().putInt("visMode", value).apply() }

    // ---------- Wi-Fi transfer ----------

    var transferEnabled: Boolean
        get() = sp.getBoolean("transferEnabled", true)
        set(value) { sp.edit().putBoolean("transferEnabled", value).apply() }
}
