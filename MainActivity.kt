package com.projectorhome.launcher

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.media.AudioManager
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
import android.view.WindowManager
import android.webkit.WebView
import android.widget.EditText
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
    private val netExecutor: ExecutorService = Executors.newSingleThreadExecutor()

    private lateinit var slideshow: Slideshow
    private lateinit var music: MusicPlayer

    private lateinit var scrim: View
    private lateinit var scroll: ScrollView
    private lateinit var clockGroup: LinearLayout
    private lateinit var weatherBox: LinearLayout
    private lateinit var weatherNow: TextView
    private lateinit var weatherDetail: TextView
    private lateinit var weatherForecast: TextView
    private lateinit var nowPlaying: TextView
    private lateinit var focusedLabel: TextView
    private lateinit var hint: TextView
    private lateinit var tilesContainer: LinearLayout
    private lateinit var saverOverlay: LinearLayout
    private lateinit var saverWeather: TextView
    private lateinit var caption: TextView
    private lateinit var root: FrameLayout
    private lateinit var footer: TextView
    private var musicSession = 0
    private var currentTrack: String? = null
    private var vis: VisualiserView? = null
    private var visAudio: AudioLevels? = null
    private var saverWeb: WebView? = null
    private var saverWebBox: FrameLayout? = null
    private var saverWebSince = 0L
    private val saverWebTick = Runnable { tickWebSaver() }

    private var apps: List<AppEntry> = emptyList()
    private val tileViews = HashMap<String, View>()
    private var firstTile: View? = null
    private var lastFocusedKey: String? = null
    private var lastSignature: String? = null
    private var askedPermission = false
    private var loadGeneration = 0
    private var pictureCount = -1
    private var resumed = false

    /** Set when opening our own screens (like Magazines) where the music should carry on. */
    private var keepMusicPlaying = false
    private var screensaverOn = false
    private var bingBusy = false

    private val idleRunnable = Runnable { enterScreensaver() }
    private val weatherTick = Runnable { refreshWeather() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)

        root = FrameLayout(this)
        val bgA = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
        val bgB = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP; alpha = 0f }
        root.addView(bgA, FrameLayout.LayoutParams(MATCH, MATCH))
        root.addView(bgB, FrameLayout.LayoutParams(MATCH, MATCH))

        // Darken the picture a little so text and tiles stay readable.
        scrim = View(this)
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

        buildScreensaver(root)

        caption = text(13f).apply {
            setBackgroundColor(0x88000000.toInt())
            setPadding(dp(10), dp(4), dp(10), dp(4))
            maxWidth = dp(640)
            visibility = View.GONE
        }
        val captionParams = FrameLayout.LayoutParams(WRAP, WRAP, Gravity.BOTTOM or Gravity.END)
        captionParams.setMargins(0, 0, dp(24), dp(16))
        root.addView(caption, captionParams)

        footer = text(12f).apply {
            alpha = 0.75f
            text = "Projector Home v" + versionName() + "\nMade by Claude and Bimmy ©2026"
        }
        val footerParams = FrameLayout.LayoutParams(WRAP, WRAP, Gravity.BOTTOM or Gravity.START)
        footerParams.setMargins(dp(24), 0, 0, dp(14))
        root.addView(footer, footerParams)

        setContentView(root)

        slideshow = Slideshow(
            bgA, bgB, imageExecutor, handler,
            { count ->
                pictureCount = count
                updateHint()
            },
            { file -> showCaption(file) }
        )
        musicSession = (getSystemService(Context.AUDIO_SERVICE) as AudioManager).generateAudioSessionId()
        music = MusicPlayer(musicSession) { name ->
            currentTrack = name
            nowPlaying.text = if (name == null) "" else "♪  $name"
            updateVisualiserText()
        }
        slideshow.showDefault()
    }

    override fun onResume() {
        super.onResume()
        resumed = true
        keepMusicPlaying = false
        clockGroup.visibility = if (prefs.showClock) View.VISIBLE else View.INVISIBLE
        if (Build.VERSION.SDK_INT >= 23 && needsStorage() && !askedPermission && !Media.hasPermission(this)) {
            askedPermission = true
            requestPermissions(Media.permissions(), REQUEST_MEDIA)
        }
        Transfer.ensureRunning(this, prefs.transferEnabled)
        Transfer.listener = { kind -> onUploadsChanged(kind) }
        startMedia()
        loadApps()
        refreshWeather()
        resetIdle()
    }

    override fun onPause() {
        super.onPause()
        resumed = false
        handler.removeCallbacks(idleRunnable)
        handler.removeCallbacks(weatherTick)
        if (screensaverOn) exitScreensaver(animate = false)
        Transfer.listener = null
        slideshow.stop()
        if (!keepMusicPlaying) music.pause()
    }

    override fun onStop() {
        super.onStop()
        // Not in onPause: the permission pop-up pauses the screen without leaving it.
        closeVisualiser()
    }

    override fun onDestroy() {
        super.onDestroy()
        slideshow.stop()
        music.stop()
        imageExecutor.shutdownNow()
        appExecutor.shutdownNow()
        netExecutor.shutdownNow()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_AUDIO) attachVisualiserAudio(quiet = false) else startMedia()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        closeVisualiser()
        if (screensaverOn) exitScreensaver(animate = true)
        goToTop() // Home pressed while already home
    }

    @Deprecated("Back does nothing on a home screen except return to the top")
    override fun onBackPressed() {
        goToTop()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val code = event.keyCode
        if (code == KeyEvent.KEYCODE_VOLUME_UP || code == KeyEvent.KEYCODE_VOLUME_DOWN || code == KeyEvent.KEYCODE_VOLUME_MUTE) {
            return super.dispatchKeyEvent(event)
        }
        val v = vis
        if (v != null) {
            handleVisualiserKey(v, event)
            return true
        }
        if (screensaverOn) {
            // Any button just wakes the screen; it doesn't also open anything.
            if (event.action == KeyEvent.ACTION_UP) exitScreensaver(animate = true)
            return true
        }
        resetIdle()
        return super.dispatchKeyEvent(event)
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
            gravity = Gravity.TOP
        }
        clockGroup = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.BOTTOM
        }
        clockGroup.addView(clock(54f))
        clockGroup.addView(dateClock(20f).apply { setPadding(dp(20), 0, 0, dp(12)) })
        header.addView(clockGroup, LinearLayout.LayoutParams(0, WRAP, 1f))

        val right = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.END
        }
        weatherBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.END
            visibility = View.GONE
        }
        weatherNow = text(30f).apply { gravity = Gravity.END }
        weatherDetail = text(15f).apply { gravity = Gravity.END; alpha = 0.9f }
        weatherForecast = text(15f).apply { gravity = Gravity.END; alpha = 0.85f; setPadding(0, dp(2), 0, 0) }
        weatherBox.addView(weatherNow)
        weatherBox.addView(weatherDetail)
        weatherBox.addView(weatherForecast)
        right.addView(weatherBox)

        nowPlaying = text(16f).apply {
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            maxWidth = dp(520)
            gravity = Gravity.END
            setPadding(0, dp(6), 0, 0)
        }
        right.addView(nowPlaying)
        header.addView(right, LinearLayout.LayoutParams(WRAP, WRAP))
        return header
    }

    private fun clock(size: Float): TextClock = TextClock(this).apply {
        format12Hour = "h:mm"
        format24Hour = "HH:mm"
        textSize = size
        setTextColor(Color.WHITE)
        setShadowLayer(8f, 0f, 2f, Color.BLACK)
        typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
    }

    private fun dateClock(size: Float): TextClock = TextClock(this).apply {
        format12Hour = "EEEE d MMMM"
        format24Hour = "EEEE d MMMM"
        textSize = size
        setTextColor(0xDDFFFFFF.toInt())
        setShadowLayer(6f, 0f, 2f, Color.BLACK)
    }

    private fun text(size: Float): TextView = TextView(this).apply {
        textSize = size
        setTextColor(Color.WHITE)
        setShadowLayer(6f, 0f, 2f, Color.BLACK)
    }

    // ---------- Screensaver ----------

    private fun buildScreensaver(root: FrameLayout) {
        saverOverlay = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.BOTTOM or Gravity.START
            setPadding(dp(56), 0, dp(56), dp(56))
            alpha = 0f
            visibility = View.GONE
        }
        saverOverlay.addView(clock(80f))
        saverOverlay.addView(dateClock(24f))
        saverWeather = text(24f).apply { setPadding(0, dp(6), 0, 0) }
        saverOverlay.addView(saverWeather)
        root.addView(saverOverlay, FrameLayout.LayoutParams(MATCH, MATCH))
    }

    private fun resetIdle() {
        handler.removeCallbacks(idleRunnable)
        val minutes = prefs.screensaverMinutes
        if (minutes > 0 && resumed) handler.postDelayed(idleRunnable, minutes * 60_000L)
    }

    private fun enterScreensaver() {
        if (!resumed || screensaverOn || vis != null) return
        if (!hasWindowFocus()) {
            resetIdle() // A menu is open; try again later.
            return
        }
        screensaverOn = true
        scroll.animate().alpha(0f).setDuration(800).start()
        footer.animate().alpha(0f).setDuration(800).start()
        if (prefs.screensaverStyle == "windowswap" && startWebSaver()) return
        showPictureSaver()
    }

    private fun showPictureSaver() {
        scrim.animate().alpha(0.4f).setDuration(800).start()
        saverOverlay.visibility = View.VISIBLE
        saverOverlay.animate().alpha(1f).setDuration(800).start()
    }

    /** WindowSwap screensaver: muted, so background music carries on. Returns false if it can't start. */
    private fun startWebSaver(): Boolean {
        val web = WindowSwapWeb.create(
            this,
            onFailed = {
                // No internet or the page failed: fall back to the pictures screensaver.
                if (screensaverOn && saverWeb != null) {
                    stopWebSaver()
                    showPictureSaver()
                }
            },
            onLoaded = { view -> WindowSwapWeb.setSound(view, false) }
        ) ?: return false

        val box = FrameLayout(this)
        box.setBackgroundColor(Color.BLACK)
        box.addView(web, FrameLayout.LayoutParams(MATCH, MATCH))
        val smallClock = clock(30f)
        val clockParams = FrameLayout.LayoutParams(WRAP, WRAP, Gravity.TOP or Gravity.END)
        clockParams.setMargins(0, dp(20), dp(32), 0)
        box.addView(smallClock, clockParams)
        box.alpha = 0f
        root.addView(box, FrameLayout.LayoutParams(MATCH, MATCH))
        box.animate().alpha(1f).setDuration(1500).start()

        saverWeb = web
        saverWebBox = box
        saverWebSince = System.currentTimeMillis()
        handler.postDelayed(saverWebTick, 1000)
        return true
    }

    private fun tickWebSaver() {
        val web = saverWeb ?: return
        WindowSwapWeb.setSound(web, false)
        val minutes = if (prefs.windowSwapMinutes > 0) prefs.windowSwapMinutes else 5
        if (System.currentTimeMillis() - saverWebSince > minutes * 60_000L) {
            saverWebSince = System.currentTimeMillis()
            WindowSwapWeb.newWindow(web)
        }
        handler.postDelayed(saverWebTick, 2000)
    }

    private fun stopWebSaver() {
        handler.removeCallbacks(saverWebTick)
        val box = saverWebBox
        val web = saverWeb
        saverWebBox = null
        saverWeb = null
        if (box != null) root.removeView(box)
        web?.destroy()
    }

    private fun exitScreensaver(animate: Boolean) {
        screensaverOn = false
        stopWebSaver()
        val duration = if (animate) 300L else 0L
        scroll.animate().alpha(1f).setDuration(duration).start()
        footer.animate().alpha(0.75f).setDuration(duration).start()
        scrim.animate().alpha(1f).setDuration(duration).start()
        saverOverlay.animate().alpha(0f).setDuration(duration)
            .withEndAction { if (!screensaverOn) saverOverlay.visibility = View.GONE }
            .start()
        resetIdle()
    }

    // ---------- Pictures and music ----------

    private fun needsStorage(): Boolean =
        prefs.pictureSource == "folder" || (prefs.musicEnabled && prefs.musicSource == "folder")

    private fun picturesDir(): String? = when (prefs.pictureSource) {
        "bing" -> Bing.dir(this).absolutePath
        "uploads" -> TransferServer.folder(this, "pictures").absolutePath
        else -> if (Media.hasPermission(this)) prefs.wallpaperDir else null
    }

    private fun musicDir(): String? =
        if (prefs.musicSource == "uploads") TransferServer.folder(this, "music").absolutePath
        else if (Media.hasPermission(this)) prefs.musicDir
        else null

    private fun startMedia() {
        val pics = picturesDir()
        if (pics != null) {
            slideshow.start(pics, prefs.slideSeconds)
        } else {
            slideshow.stop()
            slideshow.showDefault()
            pictureCount = -1
        }
        if (prefs.pictureSource == "bing") maybeRefreshBing()
        if (prefs.pictureSource != "bing" || !prefs.showCaptions) caption.visibility = View.GONE

        val songs = musicDir()
        if (prefs.musicEnabled && songs != null) {
            music.start(songs, prefs.musicShuffle, prefs.musicVolume)
        } else {
            music.stop()
        }
        updateHint()
    }

    private fun onUploadsChanged(kind: String) {
        if (!resumed) return
        if (kind == "pictures" && prefs.pictureSource == "uploads") {
            picturesDir()?.let { slideshow.start(it, prefs.slideSeconds) }
        }
        if (kind == "music" && prefs.musicSource == "uploads" && prefs.musicEnabled) {
            musicDir()?.let { music.start(it, prefs.musicShuffle, prefs.musicVolume) }
        }
    }

    private fun maybeRefreshBing() {
        if (bingBusy) return
        if (System.currentTimeMillis() - prefs.bingLastFetch < Bing.REFRESH_MS && pictureCount != 0) return
        bingBusy = true
        updateHint()
        val appContext = applicationContext
        netExecutor.execute {
            val added = try {
                Bing.refresh(appContext, prefs)
            } catch (e: Exception) {
                false
            }
            handler.post {
                bingBusy = false
                if (isFinishing) return@post
                if (added && resumed && prefs.pictureSource == "bing") {
                    slideshow.start(Bing.dir(this).absolutePath, prefs.slideSeconds)
                }
                updateHint()
            }
        }
    }

    private fun showCaption(file: java.io.File) {
        if (prefs.pictureSource != "bing" || !prefs.showCaptions) {
            caption.visibility = View.GONE
            return
        }
        val text = Bing.caption(this, file)
        caption.text = text ?: ""
        caption.visibility = if (text == null) View.GONE else View.VISIBLE
    }

    private fun updateHint() {
        val message = when {
            needsStorage() && !Media.hasPermission(this) ->
                "Storage access is off, so pictures and music from folders can't load. Turn it on in Launcher settings."
            pictureCount == 0 && prefs.pictureSource == "bing" ->
                if (bingBusy) "Downloading Bing wallpapers…" else "Couldn't get Bing wallpapers. Check the internet connection."
            pictureCount == 0 && prefs.pictureSource == "uploads" -> {
                val address = Transfer.address()
                if (address != null) "No pictures yet. Open $address on your phone or computer to add some."
                else "No pictures yet. Turn on Wi-Fi transfer in Launcher settings to add some."
            }
            pictureCount == 0 ->
                "No pictures found in ${prefs.wallpaperDir}. Choose a folder in Launcher settings."
            else -> null
        }
        hint.text = message ?: ""
        hint.visibility = if (message == null) View.GONE else View.VISIBLE
    }

    // ---------- Weather ----------

    private fun refreshWeather() {
        handler.removeCallbacks(weatherTick)
        if (!prefs.weatherEnabled || !prefs.hasWeatherPlace) {
            showWeather(null)
            return
        }
        val key = prefs.weatherKey()
        val cached = if (prefs.weatherCacheKey == key) Weather.parse(prefs.weatherCache) else null
        showWeather(cached)

        val stale = cached == null || System.currentTimeMillis() - prefs.weatherCacheTime > WEATHER_MS
        if (stale) {
            val lat = prefs.weatherLat
            val lon = prefs.weatherLon
            val fahrenheit = prefs.weatherFahrenheit
            netExecutor.execute {
                val text = try {
                    Weather.fetchJson(lat, lon, fahrenheit)
                } catch (e: Exception) {
                    null
                }
                handler.post {
                    val report = if (text != null) Weather.parse(text) else null
                    if (text != null && report != null && prefs.weatherKey() == key) {
                        prefs.weatherCache = text
                        prefs.weatherCacheKey = key
                        prefs.weatherCacheTime = System.currentTimeMillis()
                        if (resumed) showWeather(report)
                    }
                }
            }
        }
        if (resumed) handler.postDelayed(weatherTick, WEATHER_MS)
    }

    private fun showWeather(report: WeatherReport?) {
        if (report == null) {
            weatherBox.visibility = View.GONE
            saverWeather.text = ""
            return
        }
        val today = report.days.firstOrNull()
        val place = prefs.weatherName.substringBefore(",")
        val description = Weather.describe(report.codeNow)
        weatherNow.text = Weather.icon(report.codeNow) + "  " + report.tempNow + "°"
        val parts = ArrayList<String>()
        if (description.isNotEmpty()) parts.add(description)
        if (today != null) parts.add("H " + today.max + "°  L " + today.min + "°")
        parts.add(place)
        weatherDetail.text = parts.joinToString("  ·  ")
        weatherForecast.text = report.days.drop(1).take(3).joinToString("     ") {
            Weather.dayName(it.date) + " " + Weather.icon(it.code) + " " + it.max + "°/" + it.min + "°"
        }
        weatherBox.visibility = View.VISIBLE
        saverWeather.text = Weather.icon(report.codeNow) + "  " + report.tempNow + "°  " + description + "  ·  " + place
    }

    // ---------- App tiles ----------

    private fun displayName(app: AppEntry): String = prefs.customNames[app.key] ?: app.label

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
        val names = prefs.customNames
        val cols = prefs.columns
        val size = prefs.tileSize
        val byKey = apps.associateBy { it.key }
        val favs = favKeys.mapNotNull { byKey[it] }
        val others = apps
            .filter { it.key !in favKeys && it.key !in hidden }
            .sortedBy { (names[it.key] ?: it.label).lowercase() }

        val signature = favs.joinToString(",") { it.key } + "#" + others.joinToString(",") { it.key } +
            "#" + names.toString() + "#" + cols + "#" + size
        if (!force && signature == lastSignature) return
        lastSignature = signature

        tilesContainer.removeAllViews()
        tileViews.clear()
        firstTile = null

        val gap = dp(18)
        val available = resources.displayMetrics.widthPixels - dp(56) * 2
        val slot = (available - gap * (cols - 1)) / cols
        val scale = when (size) {
            0 -> 0.72f
            1 -> 0.86f
            else -> 1f
        }
        val tileW = (slot * scale).toInt()
        val tileH = tileW * 9 / 16

        sectionTitle(if (favs.isEmpty()) "Favourites  ·  hold OK on any app to add it here" else "Favourites")
        val favTiles = ArrayList<View>()
        favs.forEach { favTiles.add(appTile(it, tileH, top = true)) }
        val hdmiTile = bannerTile(KEY_HDMI, "HDMI", Banners.hdmi(), tileH) {
            Hdmi.open(this)
        }
        hdmiTile.setOnLongClickListener {
            Hdmi.choose(this)
            true
        }
        hdmiTile.setOnKeyListener { _, keyCode, event ->
            if (keyCode == KeyEvent.KEYCODE_MENU && event.action == KeyEvent.ACTION_UP) {
                Hdmi.choose(this)
                true
            } else {
                false
            }
        }
        favTiles.add(hdmiTile)
        val sealookTile = bannerTile(KEY_SEALOOK, Sealook.TITLE, Banners.sealook(), tileH) {
            startActivity(Intent(this, SealookActivity::class.java))
        }
        sealookTile.setOnLongClickListener {
            Sealook.editLink(this)
            true
        }
        sealookTile.setOnKeyListener { _, keyCode, event ->
            if (keyCode == KeyEvent.KEYCODE_MENU && event.action == KeyEvent.ACTION_UP) {
                Sealook.editLink(this)
                true
            } else {
                false
            }
        }
        favTiles.add(sealookTile)
        favTiles.add(bannerTile(KEY_RADIO, "Radio", Banners.radio(), tileH) {
            startActivity(Intent(this, RadioActivity::class.java))
        })
        favTiles.add(bannerTile(KEY_RETRO, "Retro Games", Banners.retroGames(), tileH) {
            startActivity(Intent(this, RetroGamesActivity::class.java))
        })
        favTiles.add(bannerTile(KEY_MAGAZINES, "Magazines", Banners.magazines(), tileH) {
            keepMusicPlaying = true
            startActivity(Intent(this, MagazinesActivity::class.java))
        })
        favTiles.add(bannerTile(KEY_WINDOWSWAP, "WindowSwap", Banners.windowSwap(), tileH) {
            startActivity(Intent(this, WindowSwapActivity::class.java))
        })
        favTiles.add(bannerTile(KEY_VISUALISER, "Music visualiser", Banners.visualiser(), tileH) {
            openVisualiser()
        })
        favTiles.add(actionTile(KEY_SETTINGS, "Launcher settings", android.R.drawable.ic_menu_preferences, tileH) {
            startActivity(Intent(this, SettingsActivity::class.java))
        })
        favTiles.add(actionTile(KEY_SYSTEM, "Android settings", android.R.drawable.ic_menu_manage, tileH) {
            openSafely(Intent(Settings.ACTION_SETTINGS))
        })
        addRows(favTiles, cols, tileW, tileH, gap)

        sectionTitle("All apps")
        addRows(others.map { appTile(it, tileH, top = false) }, cols, tileW, tileH, gap)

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

    private fun appTile(app: AppEntry, tileH: Int, top: Boolean): View {
        val name = displayName(app)
        // A renamed app shows its new name instead of its banner picture.
        val banner = if (prefs.customNames.containsKey(app.key)) null else app.banner
        val tile = makeTile(app.key, name, banner, app.icon, tileH, top)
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

    private fun bannerTile(key: String, label: String, banner: Drawable, tileH: Int, action: () -> Unit): View {
        val tile = makeTile(key, label, banner, null, tileH, top = true)
        tile.setOnClickListener { action() }
        return tile
    }

    private fun actionTile(key: String, label: String, iconRes: Int, tileH: Int, action: () -> Unit): View {
        val tile = makeTile(key, label, null, getDrawable(iconRes), tileH, top = true)
        tile.setOnClickListener { action() }
        return tile
    }

    private fun makeTile(key: String, label: String, banner: Drawable?, icon: Drawable?, tileH: Int, top: Boolean): View {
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
            val density = resources.displayMetrics.density
            if (icon != null) {
                val iconSize = (tileH * 0.42f).toInt()
                val image = ImageView(this).apply { setImageDrawable(icon) }
                column.addView(image, LinearLayout.LayoutParams(iconSize, iconSize))
            }
            val name = text((tileH / density * 0.13f).coerceIn(10f, 16f)).apply {
                text = label
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                gravity = Gravity.CENTER
                setPadding(dp(6), dp(4), dp(6), 0)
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
            Toast.makeText(this, "Couldn't open " + displayName(app), Toast.LENGTH_SHORT).show()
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
        option("Rename") { renameApp(app) }
        option("Hide from home screen") {
            prefs.hidden = prefs.hidden + app.key
            prefs.favourites = prefs.favourites - app.key
            lastFocusedKey = null
            buildTiles(force = true)
        }
        option("App info") {
            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + app.component.packageName))
            openSafely(intent)
        }

        AlertDialog.Builder(this, DIALOG_THEME)
            .setTitle(displayName(app))
            .setItems(labels.toTypedArray()) { _, which -> actions[which]() }
            .show()
    }

    private fun renameApp(app: AppEntry) {
        val input = EditText(this).apply {
            setText(displayName(app))
            setSingleLine()
            setSelectAllOnFocus(true)
        }
        val box = FrameLayout(this)
        box.setPadding(dp(24), dp(8), dp(24), 0)
        box.addView(input)
        val builder = AlertDialog.Builder(this, DIALOG_THEME)
            .setTitle("Rename " + app.label)
            .setView(box)
            .setPositiveButton("Save") { _, _ ->
                val newName = input.text.toString().trim()
                val names = prefs.customNames.toMutableMap()
                if (newName.isEmpty() || newName == app.label) names.remove(app.key) else names[app.key] = newName
                prefs.customNames = names
                buildTiles(force = true)
            }
            .setNegativeButton("Cancel", null)
        if (prefs.customNames.containsKey(app.key)) {
            builder.setNeutralButton("Reset name") { _, _ ->
                prefs.customNames = prefs.customNames - app.key
                buildTiles(force = true)
            }
        }
        builder.show()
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

    // ---------- Music visualiser ----------

    private fun openVisualiser() {
        if (vis != null) return
        if (screensaverOn) exitScreensaver(animate = false)
        handler.removeCallbacks(idleRunnable)
        val levels = AudioLevels()
        val v = VisualiserView(this, levels)
        v.setMode(prefs.visMode)
        root.addView(v, FrameLayout.LayoutParams(MATCH, MATCH))
        vis = v
        visAudio = levels
        updateVisualiserText()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        v.showHint("◀ ▶  visuals      OK  pause      ⏭  next song      BACK  close", 7000)
        if (hasAudioPermission()) {
            attachVisualiserAudio(quiet = false)
        } else if (Build.VERSION.SDK_INT >= 23) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), REQUEST_AUDIO)
        }
    }

    private fun closeVisualiser() {
        val v = vis ?: return
        v.onPause()
        root.removeView(v)
        visAudio?.release()
        vis = null
        visAudio = null
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        lastFocusedKey?.let { tileViews[it] }?.requestFocus()
        resetIdle()
    }

    private fun hasAudioPermission(): Boolean =
        Build.VERSION.SDK_INT < 23 || checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    private fun attachVisualiserAudio(quiet: Boolean) {
        val levels = visAudio ?: return
        val v = vis ?: return
        if (!hasAudioPermission()) {
            if (!quiet) v.showHint("The visuals can't follow the music until the Microphone permission is allowed.", 8000)
            return
        }
        if (!levels.attach(musicSession) && !quiet && currentTrack != null) {
            v.showHint("Couldn't connect the visuals to the music on this projector.", 6000)
        }
    }

    private fun updateVisualiserText() {
        val v = vis ?: return
        val track = currentTrack
        if (track == null) {
            v.setStationName("Music")
            v.setTicker("No music playing. Choose a music source in Launcher settings, or try the Radio.")
        } else {
            v.setStationName(track)
            v.setTicker("♪  " + track + if (music.isPlaying) "" else "   ·   Paused")
            if (visAudio?.isListening == false) attachVisualiserAudio(quiet = true)
        }
    }

    private fun handleVisualiserKey(v: VisualiserView, event: KeyEvent) {
        if (event.action == KeyEvent.ACTION_UP) {
            if (event.keyCode == KeyEvent.KEYCODE_BACK) closeVisualiser()
            return
        }
        if (event.action != KeyEvent.ACTION_DOWN) return
        when (event.keyCode) {
            KeyEvent.KEYCODE_DPAD_LEFT -> {
                v.setMode(v.mode - 1)
                prefs.visMode = v.mode
            }
            KeyEvent.KEYCODE_DPAD_RIGHT -> {
                v.setMode(v.mode + 1)
                prefs.visMode = v.mode
            }
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER,
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_MEDIA_PLAY, KeyEvent.KEYCODE_MEDIA_PAUSE -> {
                if (event.repeatCount == 0) {
                    music.toggle()
                    updateVisualiserText()
                }
            }
            KeyEvent.KEYCODE_MEDIA_NEXT, KeyEvent.KEYCODE_DPAD_DOWN -> {
                if (event.repeatCount == 0) music.next()
            }
        }
    }

    private fun versionName(): String = try {
        packageManager.getPackageInfo(packageName, 0).versionName ?: ""
    } catch (e: Exception) {
        ""
    }

    private fun goToTop() {
        scroll.smoothScrollTo(0, 0)
        firstTile?.requestFocus()
    }

    companion object {
        private const val REQUEST_MEDIA = 1
        private const val REQUEST_AUDIO = 2
        private const val KEY_RADIO = "__radio"
        private const val KEY_VISUALISER = "__visualiser"
        private const val KEY_WINDOWSWAP = "__windowswap"
        private const val KEY_MAGAZINES = "__magazines"
        private const val KEY_RETRO = "__retro"
        private const val KEY_HDMI = "__hdmi"
        private const val KEY_SEALOOK = "__sealook"
        private const val WEATHER_MS = 30 * 60 * 1000L
        private const val KEY_SETTINGS = "__launcher_settings"
        private const val KEY_SYSTEM = "__android_settings"
    }
}
