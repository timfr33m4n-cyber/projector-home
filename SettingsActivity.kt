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
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.io.File

class SettingsActivity : Activity() {

    private lateinit var prefs: Prefs
    private lateinit var list: LinearLayout
    private var firstRow: View? = null

    private val intervals = listOf(
        10 to "10 seconds",
        30 to "30 seconds",
        60 to "1 minute",
        300 to "5 minutes",
        900 to "15 minutes",
        3600 to "1 hour",
        0 to "Never (one random picture)"
    )
    private val volumes = listOf(20, 40, 60, 80, 100)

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
        row("Pictures folder", prefs.wallpaperDir) {
            pickFolder(prefs.wallpaperDir, "pictures", Media.IMAGE_EXT) { prefs.wallpaperDir = it }
        }
        row("Change picture every", intervalLabel(prefs.slideSeconds)) { chooseInterval() }

        section("Music")
        row("Background music", onOff(prefs.musicEnabled)) {
            prefs.musicEnabled = !prefs.musicEnabled
            build()
        }
        row("Music folder", prefs.musicDir) {
            pickFolder(prefs.musicDir, "songs", Media.AUDIO_EXT) { prefs.musicDir = it }
        }
        row("Shuffle", onOff(prefs.musicShuffle)) {
            prefs.musicShuffle = !prefs.musicShuffle
            build()
        }
        row("Volume", "${prefs.musicVolume}%") { chooseVolume() }

        section("Home screen")
        row("Show clock", onOff(prefs.showClock)) {
            prefs.showClock = !prefs.showClock
            build()
        }
        val hiddenCount = prefs.hidden.size
        row("Hidden apps", if (hiddenCount == 0) "None hidden" else "$hiddenCount hidden. Select to show them again") {
            prefs.hidden = emptySet()
            build()
        }
        row("Storage access", if (Media.hasPermission(this)) "Allowed" else "Not allowed. Select to allow") {
            requestStorage()
        }

        section("System")
        row("Android settings", "Open the projector's own settings") { open(Intent(Settings.ACTION_SETTINGS)) }
        row("Change default home app", "Pick a different home screen") { open(Intent(Settings.ACTION_HOME_SETTINGS)) }
        row("About", "Projector Home ${versionName()}") { }

        val target = if (focusIndex in 0 until list.childCount) list.getChildAt(focusIndex) else firstRow
        target?.requestFocus()
    }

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

    private fun intervalLabel(seconds: Int): String =
        intervals.firstOrNull { it.first == seconds }?.second ?: "$seconds seconds"

    private fun chooseInterval() {
        val labels = intervals.map { it.second }.toTypedArray()
        val checked = intervals.indexOfFirst { it.first == prefs.slideSeconds }
        AlertDialog.Builder(this, DIALOG_THEME)
            .setTitle("Change picture every")
            .setSingleChoiceItems(labels, checked) { dialog, which ->
                prefs.slideSeconds = intervals[which].first
                dialog.dismiss()
                build()
            }
            .show()
    }

    private fun chooseVolume() {
        val labels = volumes.map { "$it%" }.toTypedArray()
        val checked = volumes.indexOf(prefs.musicVolume)
        AlertDialog.Builder(this, DIALOG_THEME)
            .setTitle("Music volume")
            .setSingleChoiceItems(labels, checked) { dialog, which ->
                prefs.musicVolume = volumes[which]
                dialog.dismiss()
                build()
            }
            .show()
    }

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
