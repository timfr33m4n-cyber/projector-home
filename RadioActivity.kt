package com.projectorhome.launcher

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.Toast
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import java.io.File
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/** Full-screen internet radio with visuals. */
class RadioActivity : Activity() {

    private lateinit var prefs: Prefs
    private lateinit var audio: AudioLevels
    private lateinit var vis: VisualiserView
    private var player: ExoPlayer? = null
    private val handler = Handler(Looper.getMainLooper())
    private val executor: ExecutorService = Executors.newSingleThreadExecutor()

    private var stations: List<Station> = emptyList()
    private var index = 0
    private var candidates: List<String> = emptyList()
    private var candidateIndex = 0
    private var generation = 0
    private var failed = false
    private var nowTitle: String? = null
    private var sessionId = 0
    private var longPressed = false
    private var wasPlaying = false
    private val directory = HashMap<String, Station>()
    private val logos = HashMap<String, Bitmap>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        audio = AudioLevels()
        vis = VisualiserView(this, audio)
        setContentView(vis)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        vis.setMode(prefs.visMode)

        sessionId = (getSystemService(Context.AUDIO_SERVICE) as AudioManager).generateAudioSessionId()
        val p = ExoPlayer.Builder(this).build()
        p.setAudioSessionId(sessionId)
        p.setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_SPEECH)
                .build(),
            true
        )
        p.addListener(object : Player.Listener {
            override fun onMediaMetadataChanged(mediaMetadata: MediaMetadata) {
                val title = mediaMetadata.title?.toString()?.trim()
                nowTitle = if (title.isNullOrEmpty()) null else title
                updateTexts()
            }

            override fun onPlayerError(error: PlaybackException) {
                tryNextCandidate()
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                updateTexts()
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (isPlaying && !audio.isListening) attachVisuals(quiet = true)
                updateTexts()
            }
        })
        player = p

        stations = prefs.radioStations
        index = if (stations.isEmpty()) 0 else prefs.radioIndex.coerceIn(0, stations.size - 1)
        vis.showHint("▲ ▼  station      ◀ ▶  visuals      OK  pause      hold OK  my stations & search", 9000)
        if (stations.isEmpty()) {
            updateTexts()
            openStationMenu()
        } else {
            playStation(index)
        }
        askForAudioPermission()
    }

    override fun onResume() {
        super.onResume()
        vis.onResume()
    }

    override fun onPause() {
        super.onPause()
        vis.onPause()
    }

    override fun onStop() {
        super.onStop()
        // Leaving the radio (e.g. pressing Home) stops the sound.
        val p = player
        wasPlaying = p != null && p.playWhenReady
        p?.playWhenReady = false
    }

    override fun onRestart() {
        super.onRestart()
        if (wasPlaying) player?.playWhenReady = true
    }

    override fun onDestroy() {
        super.onDestroy()
        audio.release()
        player?.release()
        player = null
        executor.shutdownNow()
    }

    // ---------- Remote control ----------

    private fun isOk(keyCode: Int) =
        keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER ||
            keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (isOk(keyCode)) {
            if (event.repeatCount == 0) {
                longPressed = false
                event.startTracking()
            }
            return true
        }
        when (keyCode) {
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_CHANNEL_UP, KeyEvent.KEYCODE_MEDIA_PREVIOUS -> {
                if (event.repeatCount == 0) playStation(index - 1)
                return true
            }
            KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_CHANNEL_DOWN, KeyEvent.KEYCODE_MEDIA_NEXT -> {
                if (event.repeatCount == 0) playStation(index + 1)
                return true
            }
            KeyEvent.KEYCODE_DPAD_LEFT -> {
                changeMode(-1)
                return true
            }
            KeyEvent.KEYCODE_DPAD_RIGHT -> {
                changeMode(1)
                return true
            }
            KeyEvent.KEYCODE_MENU -> {
                openStationMenu()
                return true
            }
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_MEDIA_PLAY, KeyEvent.KEYCODE_MEDIA_PAUSE -> {
                togglePlay()
                return true
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyLongPress(keyCode: Int, event: KeyEvent): Boolean {
        if (isOk(keyCode)) {
            longPressed = true
            openStationMenu()
            return true
        }
        return super.onKeyLongPress(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
        if (isOk(keyCode)) {
            if (!longPressed && !event.isCanceled) togglePlay()
            longPressed = false
            return true
        }
        return super.onKeyUp(keyCode, event)
    }

    private fun changeMode(delta: Int) {
        vis.setMode(vis.mode + delta)
        prefs.visMode = vis.mode
    }

    private fun togglePlay() {
        val p = player ?: return
        if (failed || p.playbackState == Player.STATE_IDLE) {
            playStation(index)
            return
        }
        p.playWhenReady = !p.playWhenReady
        updateTexts()
    }

    // ---------- Playing stations ----------

    private fun playStation(i: Int) {
        if (stations.isEmpty()) return
        index = ((i % stations.size) + stations.size) % stations.size
        prefs.radioIndex = index
        val station = stations[index]
        val myGeneration = ++generation
        failed = false
        nowTitle = null
        player?.stop()
        vis.setStationName(station.name)
        showLogo(station.favicon, myGeneration)
        updateTexts()

        val known = directory[station.lookup]
        if (station.lookup.isEmpty() || known != null) {
            startCandidates(station, known)
            return
        }
        executor.execute {
            val found = try {
                Radio.lookup(station.lookup)
            } catch (e: Exception) {
                null
            }
            handler.post {
                if (myGeneration != generation || isFinishing) return@post
                if (found != null) {
                    directory[station.lookup] = found
                    if (station.favicon.isEmpty()) showLogo(found.favicon, myGeneration)
                }
                startCandidates(station, found)
            }
        }
    }

    private fun startCandidates(station: Station, found: Station?) {
        val list = ArrayList<String>()
        found?.urls?.forEach { if (it !in list) list.add(it) }
        station.urls.forEach { if (it !in list) list.add(it) }
        candidates = list
        candidateIndex = -1
        tryNextCandidate()
    }

    private fun tryNextCandidate() {
        val p = player ?: return
        candidateIndex++
        if (candidateIndex >= candidates.size) {
            failed = true
            updateTexts()
            return
        }
        p.setMediaItem(MediaItem.fromUri(candidates[candidateIndex]))
        p.prepare()
        p.playWhenReady = true
    }

    private fun updateTexts() {
        val name = stations.getOrNull(index)?.name ?: "Radio"
        val p = player
        val status = when {
            stations.isEmpty() -> "No stations yet. Hold OK to search for one."
            failed -> "Couldn't play this station. Press OK to try again, or hold OK to pick another."
            p == null -> ""
            p.playbackState == Player.STATE_IDLE || p.playbackState == Player.STATE_BUFFERING -> "Tuning in…"
            !p.playWhenReady -> "Paused"
            else -> nowTitle ?: "Live"
        }
        vis.setTicker("$name   ·   $status")
    }

    private fun showLogo(url: String, myGeneration: Int) {
        if (url.isEmpty()) {
            vis.setLogo(null)
            return
        }
        val cached = logos[url]
        if (cached != null) {
            vis.setLogo(cached)
            return
        }
        vis.setLogo(null)
        executor.execute {
            val bitmap = try {
                val file = File(cacheDir, "logo-" + url.hashCode() + ".img")
                if (!file.exists()) Http.download(url, file)
                BitmapFactory.decodeFile(file.absolutePath)
            } catch (e: Exception) {
                null
            }
            handler.post {
                if (bitmap != null) logos[url] = bitmap
                if (myGeneration == generation && !isFinishing) vis.setLogo(bitmap)
            }
        }
    }

    // ---------- Station list and search ----------

    private fun openStationMenu() {
        val labels = ArrayList<String>()
        val actions = ArrayList<() -> Unit>()
        fun option(label: String, action: () -> Unit) {
            labels.add(label)
            actions.add(action)
        }
        option("🔍   Search for a station") { searchStations() }
        stations.forEachIndexed { i, s ->
            option((if (i == index) "▶   " else "      ") + s.name) { playStation(i) }
        }
        if (stations.isNotEmpty()) {
            val current = stations[index]
            option("✕   Remove " + current.name + " from my stations") { removeCurrent() }
        }
        option("↺   Restore the preset UK talk stations") { restorePresets() }
        AlertDialog.Builder(this, DIALOG_THEME)
            .setTitle("My stations")
            .setItems(labels.toTypedArray()) { _, which -> actions[which]() }
            .show()
    }

    private fun saveStations(list: List<Station>) {
        stations = list
        prefs.radioStations = list
    }

    private fun removeCurrent() {
        if (stations.isEmpty()) return
        val removeAt = index
        saveStations(stations.filterIndexed { i, _ -> i != removeAt })
        if (stations.isEmpty()) {
            player?.stop()
            generation++
            vis.setStationName("Radio")
            vis.setLogo(null)
            updateTexts()
        } else {
            playStation(removeAt.coerceAtMost(stations.size - 1))
        }
    }

    private fun restorePresets() {
        val missing = Radio.PRESETS.filter { preset -> stations.none { it.name == preset.name } }
        saveStations(stations + missing)
        Toast.makeText(this, if (missing.isEmpty()) "All presets are already in your list" else "Added " + missing.size + " stations", Toast.LENGTH_SHORT).show()
        if (stations.size == missing.size) playStation(0)
    }

    private fun searchStations() {
        val input = EditText(this)
        input.hint = "Station name, e.g. Absolute Radio"
        input.setSingleLine()
        input.imeOptions = EditorInfo.IME_ACTION_SEARCH
        val box = FrameLayout(this)
        box.setPadding(dp(24), dp(8), dp(24), 0)
        box.addView(input)
        val dialog = AlertDialog.Builder(this, DIALOG_THEME)
            .setTitle("Search for a station")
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
            val results: List<FoundStation>? = try {
                Radio.search(query)
            } catch (e: Exception) {
                null
            }
            handler.post {
                if (isFinishing) return@post
                if (results == null) {
                    Toast.makeText(this, "Couldn't search. Check the internet connection.", Toast.LENGTH_LONG).show()
                } else if (results.isEmpty()) {
                    Toast.makeText(this, "No stations found for \"$query\"", Toast.LENGTH_LONG).show()
                    searchStations()
                } else {
                    val labels = results.map { it.station.name + "      " + it.detail }.toTypedArray()
                    AlertDialog.Builder(this, DIALOG_THEME)
                        .setTitle("Choose a station")
                        .setItems(labels) { _, which -> addAndPlay(results[which].station) }
                        .setNegativeButton("Search again") { _, _ -> searchStations() }
                        .show()
                }
            }
        }
    }

    private fun addAndPlay(station: Station) {
        val existing = stations.indexOfFirst { it.urls == station.urls || it.name == station.name }
        if (existing >= 0) {
            playStation(existing)
            return
        }
        saveStations(stations + station)
        playStation(stations.size - 1)
    }

    // ---------- Visuals permission ----------

    private fun hasAudioPermission(): Boolean =
        Build.VERSION.SDK_INT < 23 || checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    private fun askForAudioPermission() {
        if (!hasAudioPermission() && Build.VERSION.SDK_INT >= 23) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), REQUEST_AUDIO)
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_AUDIO) attachVisuals(quiet = false)
    }

    private fun attachVisuals(quiet: Boolean) {
        if (!hasAudioPermission()) {
            if (!quiet) vis.showHint("The visuals can't follow the sound until the Microphone permission is allowed.", 8000)
            return
        }
        audio.attach(sessionId)
    }

    companion object {
        private const val REQUEST_AUDIO = 7
    }
}
