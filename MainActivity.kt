package com.projectorhome.launcher

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.TextUtils
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextClock
import android.widget.TextView
import android.widget.Toast
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

class MainActivity : Activity() {

    private lateinit var prefs: Prefs
    private val handler = Handler(Looper.getMainLooper())
    private val imageExecutor: ExecutorService = Executors.newSingleThreadExecutor()
    private val appExecutor: ExecutorService = Executors.newSingleThreadExecutor()

    private lateinit var slideshow: Slideshow
    private lateinit var music: MusicPlayer

    private lateinit var scroll: ScrollView
    private lateinit var clockGroup: LinearLayout
    private lateinit var nowPlaying: TextView
    private lateinit var focusedLabel: TextView
    private lateinit var hint: TextView
    private lateinit var tilesContainer: LinearLayout

    private var apps: List<AppEntry> = emptyList()
    private val tileViews = HashMap<String, View>()
    private var firstTile: View? = null
    private var lastFocusedKey: String? = null
    private var lastSignature: String? = null
    private var askedPermission = false
    private var loadGeneration = 0
    private var pictureCount = -1

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)

        val root = FrameLayout(this)
        val bgA = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
        val bgB = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP; alpha = 0f }
        root.addView(bgA, FrameLayout.LayoutParams(MATCH, MATCH))
        root.addView(bgB, FrameLayout.LayoutParams(MATCH, MATCH))

        // Darken the picture a little so text and tiles stay readable.
        val scrim = View(this)
        scrim.background = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(0x66000000, 0x22000000, 0xAA000000.toInt())
        )
        root.addView(scrim, FrameLayout.LayoutParams(MATCH, MATCH))

        scroll = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            isFillViewport = true
            clipChildren = false
            clipToPadding = false
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(56), dp(36), dp(56), dp(48))
            clipChildren = false
            clipToPadding = false
        }
        scroll.addView(content, ViewGroup.LayoutParams(MATCH, WRAP))
        root.addView(scroll, FrameLayout.LayoutParams(MATCH, MATCH))

        content.addView(buildHeader(), LinearLayout.LayoutParams(MATCH, WRAP))

        focusedLabel = text(26f)
        focusedLabel.setPadding(0, dp(10), 0, dp(4))
        content.addView(focusedLabel, LinearLayout.LayoutParams(MATCH, WRAP))

        hint = text(16f)
        hint.setTextColor(0xFFFFD180.toInt())
        hint.visibility = View.GONE
        hint.setPadding(0, 0, 0, dp(8))
        content.addView(hint, LinearLayout.LayoutParams(MATCH, WRAP))

        tilesContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false
            clipToPadding = false
        }
        content.addView(tilesContainer, LinearLayout.LayoutParams(MATCH, WRAP))

        setContentView(root)

        slideshow = Slideshow(bgA, bgB, imageExecutor, handler) { count ->
            pictureCount = count
            updateHint()
        }
        music = MusicPlayer { name -> nowPlaying.text = if (name == null) "" else "♪  $name" }
        slideshow.showDefault()
    }

    override fun onResume() {
        super.onResume()
        clockGroup.visibility = if (prefs.showClock) View.VISIBLE else View.INVISIBLE
        if (Build.VERSION.SDK_INT >= 23 && !askedPermission && !Media.hasPermission(this)) {
            askedPermission = true
            requestPermissions(Media.permissions(), REQUEST_MEDIA)
        }
        startMedia()
        loadApps()
    }

    override fun onPause() {
        super.onPause()
        slideshow.stop()
        music.pause()
    }

    override fun onDestroy() {
        super.onDestroy()
        slideshow.stop()
        music.stop()
        imageExecutor.shutdownNow()
        appExecutor.shutdownNow()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        startMedia()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        goToTop() // Home pressed while already home
    }

    @Deprecated("Back does nothing on a home screen except return to the top")
    override fun onBackPressed() {
        goToTop()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        when (keyCode) {
            KeyEvent.KEYCODE_MEDIA_NEXT -> {
                music.next()
                return true
            }
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_MEDIA_PLAY, KeyEvent.KEYCODE_MEDIA_PAUSE -> {
                music.toggle()
                return true
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    // ---------- Header ----------

    private fun buildHeader(): View {
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        clockGroup = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.BOTTOM
        }
        val time = TextClock(this).apply {
            format12Hour = "h:mm"
            format24Hour = "HH:mm"
            textSize = 54f
            setTextColor(Color.WHITE)
            setShadowLayer(8f, 0f, 2f, Color.BLACK)
            typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
        }
        val date = TextClock(this).apply {
            format12Hour = "EEEE d MMMM"
            format24Hour = "EEEE d MMMM"
            textSize = 20f
            setTextColor(0xDDFFFFFF.toInt())
            setShadowLayer(6f, 0f, 2f, Color.BLACK)
            setPadding(dp(20), 0, 0, dp(12))
        }
        clockGroup.addView(time)
        clockGroup.addView(date)
        header.addView(clockGroup, LinearLayout.LayoutParams(0, WRAP, 1f))

        nowPlaying = text(18f).apply {
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            maxWidth = dp(520)
            gravity = Gravity.END
        }
        header.addView(nowPlaying, LinearLayout.LayoutParams(WRAP, WRAP))
        return header
    }

    private fun text(size: Float): TextView = TextView(this).apply {
        textSize = size
        setTextColor(Color.WHITE)
        setShadowLayer(6f, 0f, 2f, Color.BLACK)
    }

    // ---------- Pictures and music ----------

    private fun startMedia() {
        if (!Media.hasPermission(this)) {
            slideshow.stop()
            music.stop()
            updateHint()
            return
        }
        slideshow.start(prefs.wallpaperDir, prefs.slideSeconds)
        if (prefs.musicEnabled) {
            music.start(prefs.musicDir, prefs.musicShuffle, prefs.musicVolume)
        } else {
            music.stop()
        }
        updateHint()
    }

    private fun updateHint() {
        val message = when {
            !Media.hasPermission(this) ->
                "Storage access is off, so pictures and music can't load. Turn it on in Launcher settings."
            pictureCount == 0 ->
                "No pictures found in ${prefs.wallpaperDir}. Choose a folder in Launcher settings."
            else -> null
        }
        hint.text = message ?: ""
        hint.visibility = if (message == null) View.GONE else View.VISIBLE
    }

    // ---------- App tiles ----------

    private fun loadApps() {
        val generation = ++loadGeneration
        appExecutor.execute {
            val list = AppLoader.load(applicationContext)
            handler.post {
                if (generation != loadGeneration || isFinishing) return@post
                apps = list
                buildTiles(force = false)
            }
        }
    }

    private fun buildTiles(force: Boolean) {
        val favKeys = prefs.favourites
        val hidden = prefs.hidden
        val byKey = apps.associateBy { it.key }
        val favs = favKeys.mapNotNull { byKey[it] }
        val others = apps.filter { it.key !in favKeys && it.key !in hidden }

        val signature = favs.joinToString(",") { it.key } + "#" + others.joinToString(",") { it.key }
        if (!force && signature == lastSignature) return
        lastSignature = signature

        tilesContainer.removeAllViews()
        tileViews.clear()
        firstTile = null

        val cols = 6
        val gap = dp(18)
        val available = resources.displayMetrics.widthPixels - dp(56) * 2
        val tileW = (available - gap * (cols - 1)) / cols
        val tileH = tileW * 9 / 16

        sectionTitle(if (favs.isEmpty()) "Favourites  ·  hold OK on any app to add it here" else "Favourites")
        val favTiles = ArrayList<View>()
        favs.forEach { favTiles.add(appTile(it, top = true)) }
        favTiles.add(actionTile(KEY_SETTINGS, "Launcher settings", android.R.drawable.ic_menu_preferences) {
            startActivity(Intent(this, SettingsActivity::class.java))
        })
        favTiles.add(actionTile(KEY_SYSTEM, "Android settings", android.R.drawable.ic_menu_manage) {
            openSafely(Intent(Settings.ACTION_SETTINGS))
        })
        addRows(favTiles, cols, tileW, tileH, gap)

        sectionTitle("All apps")
        addRows(others.map { appTile(it, top = false) }, cols, tileW, tileH, gap)

        val target = lastFocusedKey?.let { tileViews[it] } ?: firstTile
        target?.requestFocus()
    }

    private fun sectionTitle(title: String) {
        val tv = text(15f).apply {
            text = title.uppercase()
            letterSpacing = 0.08f
            alpha = 0.85f
            setPadding(0, dp(16), 0, dp(10))
        }
        tilesContainer.addView(tv, LinearLayout.LayoutParams(MATCH, WRAP))
    }

    private fun addRows(tiles: List<View>, cols: Int, w: Int, h: Int, gap: Int) {
        tiles.chunked(cols).forEach { rowTiles ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                clipChildren = false
                clipToPadding = false
            }
            rowTiles.forEachIndexed { i, tile ->
                val lp = LinearLayout.LayoutParams(w, h)
                if (i < cols - 1) lp.marginEnd = gap
                row.addView(tile, lp)
            }
            val rowParams = LinearLayout.LayoutParams(MATCH, WRAP)
            rowParams.bottomMargin = gap
            tilesContainer.addView(row, rowParams)
        }
    }

    private fun appTile(app: AppEntry, top: Boolean): View {
        val tile = makeTile(app.key, app.label, app.banner, app.icon, top)
        tile.setOnClickListener { launch(app) }
        tile.setOnLongClickListener {
            showAppOptions(app)
            true
        }
        tile.setOnKeyListener { _, keyCode, event ->
            if (keyCode == KeyEvent.KEYCODE_MENU && event.action == KeyEvent.ACTION_UP) {
                showAppOptions(app)
                true
            } else {
                false
            }
        }
        return tile
    }

    private fun actionTile(key: String, label: String, iconRes: Int, action: () -> Unit): View {
        val tile = makeTile(key, label, null, getDrawable(iconRes), top = true)
        tile.setOnClickListener { action() }
        return tile
    }

    private fun makeTile(key: String, label: String, banner: Drawable?, icon: Drawable?, top: Boolean): View {
        val tile = FrameLayout(this).apply {
            isFocusable = true
            isClickable = true
            background = getDrawable(R.drawable.tile_bg)
            setPadding(dp(4), dp(4), dp(4), dp(4))
        }
        if (banner != null) {
            val image = ImageView(this).apply {
                setImageDrawable(banner)
                scaleType = ImageView.ScaleType.FIT_XY
            }
            tile.addView(image, FrameLayout.LayoutParams(MATCH, MATCH))
        } else {
            val column = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
            }
            if (icon != null) {
                val image = ImageView(this).apply { setImageDrawable(icon) }
                column.addView(image, LinearLayout.LayoutParams(dp(52), dp(52)))
            }
            val name = text(14f).apply {
                text = label
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                gravity = Gravity.CENTER
                setPadding(dp(6), dp(6), dp(6), 0)
            }
            column.addView(name, LinearLayout.LayoutParams(MATCH, WRAP))
            tile.addView(column, FrameLayout.LayoutParams(MATCH, MATCH))
        }

        tile.setOnFocusChangeListener { v, hasFocus ->
            val scale = if (hasFocus) 1.1f else 1f
            v.animate().scaleX(scale).scaleY(scale).setDuration(150).start()
            v.translationZ = if (hasFocus) dp(8).toFloat() else 0f
            if (hasFocus) {
                lastFocusedKey = key
                focusedLabel.text = label
                if (top) scroll.smoothScrollTo(0, 0)
            }
        }

        tileViews[key] = tile
        if (firstTile == null) firstTile = tile
        return tile
    }

    private fun launch(app: AppEntry) {
        val intent = Intent(Intent.ACTION_MAIN)
        intent.component = app.component
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        try {
            startActivity(intent)
        } catch (e: Exception) {
            Toast.makeText(this, "Couldn't open ${app.label}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun showAppOptions(app: AppEntry) {
        val labels = ArrayList<String>()
        val actions = ArrayList<() -> Unit>()
        fun option(label: String, action: () -> Unit) {
            labels.add(label)
            actions.add(action)
        }

        val favs = prefs.favourites
        if (app.key in favs) {
            option("Remove from favourites") {
                prefs.favourites = favs - app.key
                buildTiles(force = true)
            }
            option("Move left") { moveFavourite(app.key, -1) }
            option("Move right") { moveFavourite(app.key, 1) }
        } else {
            option("Add to favourites") {
                prefs.favourites = favs + app.key
                buildTiles(force = true)
            }
        }
        option("Hide from home screen") {
            prefs.hidden = prefs.hidden + app.key
            prefs.favourites = prefs.favourites - app.key
            lastFocusedKey = null
            buildTiles(force = true)
        }
        option("App info") {
            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${app.component.packageName}"))
            openSafely(intent)
        }

        AlertDialog.Builder(this, DIALOG_THEME)
            .setTitle(app.label)
            .setItems(labels.toTypedArray()) { _, which -> actions[which]() }
            .show()
    }

    private fun moveFavourite(key: String, delta: Int) {
        val list = prefs.favourites.toMutableList()
        val i = list.indexOf(key)
        val j = i + delta
        if (i < 0 || j < 0 || j >= list.size) return
        list[i] = list[j]
        list[j] = key
        prefs.favourites = list
        buildTiles(force = true)
    }

    private fun openSafely(intent: Intent) {
        try {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(intent)
        } catch (e: Exception) {
            Toast.makeText(this, "Not available on this device", Toast.LENGTH_SHORT).show()
        }
    }

    private fun goToTop() {
        scroll.smoothScrollTo(0, 0)
        firstTile?.requestFocus()
    }

    companion object {
        private const val REQUEST_MEDIA = 1
        private const val KEY_SETTINGS = "__launcher_settings"
        private const val KEY_SYSTEM = "__android_settings"
    }
}
