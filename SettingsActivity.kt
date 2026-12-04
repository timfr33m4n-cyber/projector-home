package com.projectorhome.launcher

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.io.File
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

class SettingsActivity : Activity() {

    private lateinit var prefs: Prefs
    private lateinit var list: LinearLayout
    private var firstRow: View? = null
    private val executor: ExecutorService = Executors.newSingleThreadExecutor()

    private val intervals = listOf(
        10 to "10 seconds",
        30 to "30 seconds",
        60 to "1 minute",
        300 to "5 minutes",
        900 to "15 minutes",
        3600 to "1 hour",
        0 to "Never (one random picture)"
    )
    private val pictureSources = listOf(
        "uploads" to "Wi-Fi uploads",
        "folder" to "A folder (e.g. USB stick)",
        "bing" to "Bing daily wallpapers"
    )
    private val musicSources = listOf(
        "uploads" to "Wi-Fi uploads",
        "folder" to "A folder (e.g. USB stick)"
    )
    private val saverTimes = listOf(
        0 to "Off",
        1 to "1 minute",
        2 to "2 minutes",
        5 to "5 minutes",
        10 to "10 minutes",
        15 to "15 minutes"
    )
    private val saverStyles = listOf(
        "pictures" to "Pictures & clock",
        "windowswap" to "WindowSwap (a window somewhere in the world)"
    )
    private val swapTimes = listOf(
        0 to "Off",
        2 to "2 minutes",
        5 to "5 minutes",
        10 to "10 minutes",
        15 to "15 minutes"
    )
    private val autoTurnTimes = listOf(
        0 to "Off",
        10 to "10 seconds",
        20 to "20 seconds",
        30 to "30 seconds",
        60 to "1 minute"
    )
    private val tileSizes = listOf(0 to "Small", 1 to "Medium", 2 to "Large")
    private val columnChoices = (4..8).map { it to "$it per row" }
    private val volumes = listOf(20, 40, 60, 80, 100).map { it to "$it%" }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        val scroll = ScrollView(this)
        scroll.setBackgroundColor(0xFF0E1621.toInt())
        list = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(96), dp(40), dp(96), dp(40))
        }
        scroll.addView(list, ViewGroup.LayoutParams(MATCH, WRAP))
        setContentView(scroll)
    }

    override fun onResume() {
        super.onResume()
        build()
    }

    override fun onDestroy() {
        super.onDestroy()
        executor.shutdownNow()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (!Media.hasPermission(this)) {
            Toast.makeText(this, "Turn on Files and media / Storage here", Toast.LENGTH_LONG).show()
            openAppInfo()
        }
        build()
    }

    private fun build() {
        var focusIndex = -1
        for (i in 0 until list.childCount) {
            if (list.getChildAt(i).isFocused) focusIndex = i
        }
        list.removeAllViews()
        firstRow = null

        heading("Launcher settings")

        section("Pictures")
        row("Picture source", label(pictureSources, prefs.pictureSource)) {
            choose("Picture source", pictureSources, prefs.pictureSource) { prefs.pictureSource = it }
        }
        if (prefs.pictureSource == "folder") {
            row("Pictures folder", prefs.wallpaperDir) {
                pickFolder(prefs.wallpaperDir, "pictures", Media.IMAGE_EXT) { prefs.wallpaperDir = it }
            }
        }
        row("Change picture every", label(intervals, prefs.slideSeconds)) {
            choose("Change picture every", intervals, prefs.slideSeconds) { prefs.slideSeconds = it }
        }
        if (prefs.pictureSource == "bing") {
            row("Show picture captions", onOff(prefs.showCaptions)) {
                prefs.showCaptions = !prefs.showCaptions
                build()
            }
        }

        section("Music")
        row("Background music", onOff(prefs.musicEnabled)) {
            prefs.musicEnabled = !prefs.musicEnabled
            build()
        }
        row("Music source", label(musicSources, prefs.musicSource)) {
            choose("Music source", musicSources, prefs.musicSource) { prefs.musicSource = it }
        }
        if (prefs.musicSource == "folder") {
            row("Music folder", prefs.musicDir) {
                pickFolder(prefs.musicDir, "songs", Media.AUDIO_EXT) { prefs.musicDir = it }
            }
        }
        row("Shuffle", onOff(prefs.musicShuffle)) {
            prefs.musicShuffle = !prefs.musicShuffle
            build()
        }
        row("Volume", prefs.musicVolume.toString() + "%") {
            choose("Music volume", volumes, prefs.musicVolume) { prefs.musicVolume = it }
        }

        section("Weather")
        row("Show weather", onOff(prefs.weatherEnabled)) {
            prefs.weatherEnabled = !prefs.weatherEnabled
            build()
        }
        row("Location", if (prefs.hasWeatherPlace) prefs.weatherName else "Not set. Select to search for your town") {
            searchLocation()
        }
        row("Units", if (prefs.weatherFahrenheit) "Fahrenheit (°F)" else "Celsius (°C)") {
            prefs.weatherFahrenheit = !prefs.weatherFahrenheit
            build()
        }

        section("Screensaver")
        row("Start screensaver after", label(saverTimes, prefs.screensaverMinutes)) {
            choose("Start screensaver after", saverTimes, prefs.screensaverMinutes) { prefs.screensaverMinutes = it }
        }

        row("Screensaver style", label(saverStyles, prefs.screensaverStyle)) {
            choose("Screensaver style", saverStyles, prefs.screensaverStyle) { prefs.screensaverStyle = it }
        }

        section("WindowSwap")
        row("New window every", label(swapTimes, prefs.windowSwapMinutes)) {
            choose("New window every", swapTimes, prefs.windowSwapMinutes) { prefs.windowSwapMinutes = it }
        }

        row("WindowSwap sound", onOff(prefs.windowSwapSound) + "   (▲ ▼ also switches it while watching)") {
            prefs.windowSwapSound = !prefs.windowSwapSound
            build()
        }

        section("Magazines")
        row("Auto page turn", label(autoTurnTimes, prefs.magazineAutoTurn)) {
            choose("Auto page turn", autoTurnTimes, prefs.magazineAutoTurn) { prefs.magazineAutoTurn = it }
        }

        section("Home screen")
        row("Tiles per row", label(columnChoices, prefs.columns)) {
            choose("Tiles per row", columnChoices, prefs.columns) { prefs.columns = it }
        }
        row("Tile size", label(tileSizes, prefs.tileSize)) {
            choose("Tile size", tileSizes, prefs.tileSize) { prefs.tileSize = it }
        }
        row("Show clock", onOff(prefs.showClock)) {
            prefs.showClock = !prefs.showClock
            build()
        }
        val renamed = prefs.customNames.size
        row("Renamed apps", if (renamed == 0) "None. Hold OK on an app to rename it" else "$renamed renamed. Select to reset all names") {
            if (renamed > 0) {
                prefs.customNames = emptyMap()
                build()
            }
        }
        val hiddenCount = prefs.hidden.size
        row("Hidden apps", if (hiddenCount == 0) "None hidden" else "$hiddenCount hidden. Select to show them again") {
            prefs.hidden = emptySet()
            build()
        }
        row("Storage access", if (Media.hasPermission(this)) "Allowed" else "Not allowed. Select to allow (needed for folders)") {
            requestStorage()
        }

        section("Wi-Fi transfer")
        row("Wi-Fi transfer", onOff(prefs.transferEnabled)) {
            prefs.transferEnabled = !prefs.transferEnabled
            Transfer.ensureRunning(this, prefs.transferEnabled)
            build()
        }
        if (prefs.transferEnabled) {
            Transfer.ensureRunning(this, true)
            val address = Transfer.address()
            row(
                "Upload address",
                if (address != null) "On your phone or computer, open  $address" else "Not connected to a network"
            ) {
                build()
            }
        }

        section("System")
        row("Android settings", "Open the projector's own settings") { open(Intent(Settings.ACTION_SETTINGS)) }
        row("Change default home app", "Pick a different home screen") { open(Intent(Settings.ACTION_HOME_SETTINGS)) }
        row("About", "Projector Home v" + versionName() + "   ·   Made by Claude and Bimmy ©2026") { }

        val target = if (focusIndex in 0 until list.childCount) list.getChildAt(focusIndex) else firstRow
        target?.requestFocus()
    }

    // ---------- Building blocks ----------

    private fun heading(title: String) {
        val tv = TextView(this).apply {
            text = title
            textSize = 32f
            setTextColor(Color.WHITE)
            setPadding(0, 0, 0, dp(8))
        }
        list.addView(tv, LinearLayout.LayoutParams(MATCH, WRAP))
    }

    private fun section(title: String) {
        val tv = TextView(this).apply {
            text = title.uppercase()
            textSize = 14f
            letterSpacing = 0.1f
            setTextColor(0xFF4FC3F7.toInt())
            setPadding(0, dp(24), 0, dp(8))
        }
        list.addView(tv, LinearLayout.LayoutParams(MATCH, WRAP))
    }

    private fun row(title: String, value: String, onClick: () -> Unit) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            isFocusable = true
            isClickable = true
            background = getDrawable(R.drawable.row_bg)
            setPadding(dp(20), dp(12), dp(20), dp(12))
            setOnClickListener { onClick() }
        }
        row.addView(TextView(this).apply {
            text = title
            textSize = 20f
            setTextColor(Color.WHITE)
        })
        row.addView(TextView(this).apply {
            text = value
            textSize = 15f
            setTextColor(0xFFB0BEC5.toInt())
        })
        val lp = LinearLayout.LayoutParams(MATCH, WRAP)
        lp.bottomMargin = dp(8)
        list.addView(row, lp)
        if (firstRow == null) firstRow = row
    }

    private fun onOff(value: Boolean) = if (value) "On" else "Off"

    private fun <T> label(options: List<Pair<T, String>>, value: T): String =
        options.firstOrNull { it.first == value }?.second ?: value.toString()

    private fun <T> choose(title: String, options: List<Pair<T, String>>, current: T, save: (T) -> Unit) {
        val labels = options.map { it.second }.toTypedArray()
        val checked = options.indexOfFirst { it.first == current }
        AlertDialog.Builder(this, DIALOG_THEME)
            .setTitle(title)
            .setSingleChoiceItems(labels, checked) { dialog, which ->
                save(options[which].first)
                dialog.dismiss()
                build()
            }
            .show()
    }

    // ---------- Weather location ----------

    private fun searchLocation() {
        val input = EditText(this).apply {
            hint = "Town or city"
            setSingleLine()
            imeOptions = EditorInfo.IME_ACTION_SEARCH
        }
        val box = FrameLayout(this)
        box.setPadding(dp(24), dp(8), dp(24), 0)
        box.addView(input)
        val dialog = AlertDialog.Builder(this, DIALOG_THEME)
            .setTitle("Search for your town")
            .setView(box)
            .setPositiveButton("Search", null)
            .setNegativeButton("Cancel", null)
            .create()
        val search = {
            val query = input.text.toString().trim()
            if (query.length >= 2) {
                dialog.dismiss()
                runSearch(query)
            } else {
                Toast.makeText(this, "Type at least 2 letters", Toast.LENGTH_SHORT).show()
            }
        }
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener { search() }
        }
        input.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEARCH || actionId == EditorInfo.IME_ACTION_DONE) {
                search()
                true
            } else {
                false
            }
        }
        dialog.show()
    }

    private fun runSearch(query: String) {
        Toast.makeText(this, "Searching…", Toast.LENGTH_SHORT).show()
        executor.execute {
            val results: List<Place>? = try {
                Weather.search(query)
            } catch (e: Exception) {
                null
            }
            runOnUiThread {
                if (isFinishing) return@runOnUiThread
                if (results == null) {
                    Toast.makeText(this, "Couldn't search. Check the internet connection.", Toast.LENGTH_LONG).show()
                } else if (results.isEmpty()) {
                    Toast.makeText(this, "No places found for \"$query\"", Toast.LENGTH_LONG).show()
                    searchLocation()
                } else {
                    AlertDialog.Builder(this, DIALOG_THEME)
                        .setTitle("Choose your location")
                        .setItems(results.map { it.label() }.toTypedArray()) { _, which ->
                            prefs.setWeatherPlace(results[which])
                            prefs.weatherEnabled = true
                            build()
                        }
                        .setNegativeButton("Search again") { _, _ -> searchLocation() }
                        .show()
                }
            }
        }
    }

    // ---------- Folders and permissions ----------

    private fun pickFolder(current: String, kind: String, extensions: Set<String>, save: (String) -> Unit) {
        if (!Media.hasPermission(this)) {
            requestStorage()
            return
        }
        FolderPicker(this, kind, extensions) { folder ->
            save(folder.absolutePath)
            build()
        }.show(File(current))
    }

    private fun requestStorage() {
        if (Media.hasPermission(this)) {
            Toast.makeText(this, "Storage access is already allowed", Toast.LENGTH_SHORT).show()
        } else if (Build.VERSION.SDK_INT >= 23) {
            requestPermissions(Media.permissions(), 1)
        }
    }

    private fun openAppInfo() {
        open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
    }

    private fun open(intent: Intent) {
        try {
            startActivity(intent)
        } catch (e: Exception) {
            Toast.makeText(this, "Not available on this device", Toast.LENGTH_SHORT).show()
        }
    }

    private fun versionName(): String = try {
        packageManager.getPackageInfo(packageName, 0).versionName ?: ""
    } catch (e: Exception) {
        ""
    }
}
