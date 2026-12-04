package com.projectorhome.launcher

import android.media.audiofx.Visualizer
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sqrt

/** Listens to one audio session and turns the sound into levels the visuals can use. */
class AudioLevels {

    val bands = FloatArray(BANDS)
    val peaks = FloatArray(BANDS)
    private val targets = FloatArray(BANDS)

    @Volatile
    var wave: ByteArray = ByteArray(0)
        private set

    @Volatile
    var bass = 0f
        private set

    @Volatile
    var mid = 0f
        private set

    @Volatile
    var treble = 0f
        private set

    @Volatile
    private var lastData = 0L

    private var visualizer: Visualizer? = null
    private var session = -1

    val isListening: Boolean get() = visualizer != null

    /** Needs the RECORD_AUDIO permission. Returns false if it couldn't attach. */
    fun attach(sessionId: Int): Boolean {
        if (sessionId == session && visualizer != null) return true
        release()
        if (sessionId <= 0) return false
        return try {
            val v = Visualizer(sessionId)
            val range = Visualizer.getCaptureSizeRange()
            v.setCaptureSize(range[1].coerceAtMost(1024))
            v.setDataCaptureListener(object : Visualizer.OnDataCaptureListener {
                override fun onWaveFormDataCapture(vis: Visualizer?, waveform: ByteArray?, samplingRate: Int) {
                    if (waveform != null) {
                        wave = waveform.copyOf()
                        lastData = System.currentTimeMillis()
                    }
                }

                override fun onFftDataCapture(vis: Visualizer?, fft: ByteArray?, samplingRate: Int) {
                    if (fft != null) onFft(fft)
                }
            }, Visualizer.getMaxCaptureRate(), true, true)
            v.setEnabled(true)
            visualizer = v
            session = sessionId
            true
        } catch (t: Throwable) {
            false
        }
    }

    fun release() {
        val v = visualizer
        visualizer = null
        session = -1
        if (v != null) {
            try {
                v.setEnabled(false)
                v.release()
            } catch (t: Throwable) {
                // Already gone.
            }
        }
    }

    private fun onFft(fft: ByteArray) {
        val n = fft.size / 2
        if (n < 4) return
        val mags = FloatArray(n)
        for (k in 1 until n) {
            val re = fft[2 * k].toFloat()
            val im = fft[2 * k + 1].toFloat()
            mags[k] = sqrt(re * re + im * im)
        }
        // Spread the frequencies over the bands on a log scale, like a real graphic EQ.
        for (b in 0 until BANDS) {
            val lo = n.toDouble().pow(b.toDouble() / BANDS).toInt().coerceIn(1, n - 1)
            val hi = n.toDouble().pow((b + 1).toDouble() / BANDS).toInt().coerceIn(lo + 1, n)
            var m = 0f
            for (k in lo until hi) m = max(m, mags[k])
            val db = 20f * log10(m + 1f)
            targets[b] = ((db - 6f) / 36f).coerceIn(0f, 1f)
        }
        lastData = System.currentTimeMillis()
    }

    /** Call once per frame: smooths the levels so they rise fast and fall gently. */
    fun tick() {
        val silent = System.currentTimeMillis() - lastData > 600
        for (i in 0 until BANDS) {
            val target = if (silent) 0f else targets[i]
            bands[i] = if (target > bands[i]) bands[i] + (target - bands[i]) * 0.6f else bands[i] * 0.88f
            peaks[i] = if (bands[i] > peaks[i]) bands[i] else (peaks[i] - 0.012f).coerceAtLeast(0f)
        }
        bass = average(0, 6)
        mid = average(6, 20)
        treble = average(20, BANDS)
    }

    private fun average(from: Int, to: Int): Float {
        var sum = 0f
        for (i in from until to) sum += bands[i]
        return sum / (to - from)
    }

    companion object {
        const val BANDS = 32
    }
}
