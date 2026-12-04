package com.projectorhome.launcher

import android.media.AudioAttributes
import android.media.MediaPlayer
import java.io.File

/** Plays every audio file in a folder on a loop. */
class MusicPlayer(private val sessionId: Int, private val onTrackChanged: (String?) -> Unit) {
    private var player: MediaPlayer? = null
    private var tracks: List<File> = emptyList()
    private var index = 0
    private var failures = 0
    private var dir: String? = null
    private var shuffle = true
    private var volume = 0.6f
    private var playing = false

    val isPlaying: Boolean get() = playing

    fun start(dir: String, shuffle: Boolean, volumePercent: Int) {
        volume = volumePercent.coerceIn(0, 100) / 100f
        if (dir != this.dir || shuffle != this.shuffle || player == null) {
            this.dir = dir
            this.shuffle = shuffle
            val list = Media.filesIn(dir, Media.AUDIO_EXT).sortedBy { it.name.lowercase() }
            tracks = if (shuffle) list.shuffled() else list
            index = 0
            failures = 0
            playCurrent()
        } else {
            try {
                player?.setVolume(volume, volume)
                player?.start()
                playing = true
            } catch (e: Exception) {
                playCurrent()
            }
        }
    }

    fun pause() {
        try {
            player?.pause()
        } catch (e: Exception) {
            // Player was not in a state that can pause; nothing to do.
        }
        playing = false
    }

    fun toggle() {
        if (playing) {
            pause()
        } else {
            try {
                player?.start()
                playing = player != null
            } catch (e: Exception) {
                playCurrent()
            }
        }
    }

    fun next() {
        if (tracks.isEmpty()) return
        index = (index + 1) % tracks.size
        playCurrent()
    }

    fun stop() {
        releasePlayer()
        tracks = emptyList()
        dir = null
        playing = false
        onTrackChanged(null)
    }

    private fun playCurrent() {
        releasePlayer()
        if (tracks.isEmpty()) {
            playing = false
            onTrackChanged(null)
            return
        }
        val file = tracks[index % tracks.size]
        val mp = MediaPlayer()
        try {
            // A fixed session lets the visualiser keep listening from one song to the next.
            if (sessionId > 0) mp.audioSessionId = sessionId
            mp.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            mp.setDataSource(file.absolutePath)
            mp.setOnCompletionListener {
                failures = 0
                next()
            }
            mp.setOnErrorListener { _, _, _ ->
                skipBroken()
                true
            }
            mp.prepare()
            mp.setVolume(volume, volume)
            mp.start()
            player = mp
            playing = true
            onTrackChanged(file.nameWithoutExtension)
        } catch (e: Exception) {
            mp.release()
            skipBroken()
        }
    }

    private fun skipBroken() {
        failures++
        if (failures < tracks.size) {
            next()
        } else {
            releasePlayer()
            playing = false
            onTrackChanged(null)
        }
    }

    private fun releasePlayer() {
        try {
            player?.release()
        } catch (e: Exception) {
            // Ignore: we're throwing it away anyway.
        }
        player = null
    }
}
