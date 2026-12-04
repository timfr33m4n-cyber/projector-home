package com.projectorhome.launcher

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.LruCache
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.TextView
import android.widget.Toast
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import kotlin.math.max

/**
 * Shows a magazine as two-page spreads with a page-turn animation.
 * Spread 0 is the cover on its own (on the right, like a closed magazine),
 * then pages 1-2, 3-4 and so on.
 */
class PageFlipView(
    context: Context,
    private val pageAt: (Int) -> Bitmap?,
    private val isFailed: (Int) -> Boolean
) : View(context) {

    var pageCount = 0
    var aspect = 0.72f
    var onSpreadChanged: ((Int) -> Unit)? = null

    var spread = 0
        private set

    var zoomed = false
        private set

    private var flipTo = -1
    private var flipStart = 0L
    private var focusX = 0.5f
    private var focusY = 0.25f
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val shadePaint = Paint()
    private val spinePaint = Paint()
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()

    init {
        textPaint.color = 0xFF9E9E9E.toInt()
        textPaint.textAlign = Paint.Align.CENTER
        textPaint.textSize = 18f * resources.displayMetrics.density
    }

    val spreadCount: Int get() = if (pageCount <= 0) 0 else pageCount / 2 + 1

    fun leftOf(s: Int): Int = if (s <= 0 || 2 * s - 1 >= pageCount) -1 else 2 * s - 1

    fun rightOf(s: Int): Int {
        if (s < 0) return -1
        val r = if (s == 0) 0 else 2 * s
        return if (r < pageCount) r else -1
    }

    fun setSpread(s: Int) {
        flipTo = -1
        spread = s.coerceIn(0, max(0, spreadCount - 1))
        invalidate()
        onSpreadChanged?.invoke(spread)
    }

    /** Animated page turn. Returns false at the start or end of the magazine. */
    fun flip(delta: Int): Boolean {
        if (zoomed) return false
        if (flipTo >= 0) {
            // A turn is already happening: finish it straight away.
            spread = flipTo
            flipTo = -1
            onSpreadChanged?.invoke(spread)
        }
        val target = spread + delta
        if (target < 0 || target >= spreadCount) return false
        flipTo = target
        flipStart = SystemClock.uptimeMillis()
        invalidate()
        return true
    }

    fun jump(delta: Int) {
        if (!zoomed) setSpread(spread + delta)
    }

    fun setZoom(on: Boolean) {
        zoomed = on
        focusX = if (leftOf(spread) < 0) 0.75f else 0.25f
        focusY = 0.25f
        invalidate()
    }

    fun pan(dx: Int, dy: Int) {
        focusX = (focusX + dx * 0.12f).coerceIn(0f, 1f)
        focusY = (focusY + dy * 0.15f).coerceIn(0f, 1f)
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawColor(0xFF15110E.toInt())
        if (pageCount <= 0 || width == 0 || height == 0) return
        val w = width.toFloat()
        val h = height.toFloat()
        var pageH = h * 0.92f
        var pageW = pageH * aspect
        if (pageW * 2f > w * 0.96f) {
            pageW = w * 0.48f
            pageH = pageW / aspect
        }
        val spine = w / 2f
        val top = (h - pageH) / 2f
        val bottom = top + pageH

        canvas.save()
        if (zoomed) {
            val px = spine - pageW + focusX * pageW * 2f
            val py = top + focusY * pageH
            canvas.scale(ZOOM, ZOOM, px, py)
        }

        val to = flipTo
        if (to < 0) {
            drawPage(canvas, leftOf(spread), spine - pageW, top, spine, bottom)
            drawPage(canvas, rightOf(spread), spine, top, spine + pageW, bottom)
            drawSpine(canvas, spine, top, bottom, pageW)
        } else {
            val raw = ((SystemClock.uptimeMillis() - flipStart) / FLIP_MS.toFloat()).coerceIn(0f, 1f)
            val p = raw * raw * (3f - 2f * raw)
            if (to > spread) {
                // Turning forward: the right-hand page folds over to the left.
                drawPage(canvas, leftOf(spread), spine - pageW, top, spine, bottom)
                drawPage(canvas, rightOf(to), spine, top, spine + pageW, bottom)
                if (p < 0.5f) {
                    val leaf = pageW * (1f - 2f * p)
                    drawPage(canvas, rightOf(spread), spine, top, spine + leaf, bottom)
                    shade(canvas, spine, top, spine + leaf, bottom, p * 2f)
                } else {
                    val leaf = pageW * (2f * p - 1f)
                    drawPage(canvas, leftOf(to), spine - leaf, top, spine, bottom)
                    shade(canvas, spine - leaf, top, spine, bottom, (1f - p) * 2f)
                }
            } else {
                // Turning back: the left-hand page folds over to the right.
                drawPage(canvas, leftOf(to), spine - pageW, top, spine, bottom)
                drawPage(canvas, rightOf(spread), spine, top, spine + pageW, bottom)
                if (p < 0.5f) {
                    val leaf = pageW * (1f - 2f * p)
                    drawPage(canvas, leftOf(spread), spine - leaf, top, spine, bottom)
                    shade(canvas, spine - leaf, top, spine, bottom, p * 2f)
                } else {
                    val leaf = pageW * (2f * p - 1f)
                    drawPage(canvas, rightOf(to), spine, top, spine + leaf, bottom)
                    shade(canvas, spine, top, spine + leaf, bottom, (1f - p) * 2f)
                }
            }
            drawSpine(canvas, spine, top, bottom, pageW)
            if (raw >= 1f) {
                spread = to
                flipTo = -1
                onSpreadChanged?.invoke(spread)
            }
            postInvalidateOnAnimation()
        }
        canvas.restore()
    }

    private fun drawPage(canvas: Canvas, index: Int, l: Float, t: Float, r: Float, b: Float) {
        if (index < 0 || r - l < 1f) return
        rect.set(l, t, r, b)
        val bitmap = pageAt(index)
        if (bitmap != null) {
            paint.color = Color.WHITE
            canvas.drawBitmap(bitmap, null, rect, paint)
        } else {
            paint.color = 0xFF2B2622.toInt()
            canvas.drawRect(rect, paint)
            if (r - l > 120f) {
                val message = if (isFailed(index)) "Couldn't load this page" else "Loading…"
                canvas.drawText(message, (l + r) / 2f, (t + b) / 2f, textPaint)
            }
        }
    }

    private fun shade(canvas: Canvas, l: Float, t: Float, r: Float, b: Float, amount: Float) {
        if (r - l < 1f) return
        shadePaint.color = Color.argb((amount.coerceIn(0f, 1f) * 110f).toInt(), 0, 0, 0)
        canvas.drawRect(l, t, r, b, shadePaint)
    }

    private fun drawSpine(canvas: Canvas, spine: Float, top: Float, bottom: Float, pageW: Float) {
        val half = pageW * 0.05f
        spinePaint.shader = LinearGradient(
            spine - half, 0f, spine + half, 0f,
            intArrayOf(0x00000000, 0x66000000, 0x00000000), null, Shader.TileMode.CLAMP
        )
        canvas.drawRect(spine - half, top, spine + half, bottom, spinePaint)
    }

    companion object {
        private const val ZOOM = 2.2f
        private const val FLIP_MS = 650L
    }
}

/** Reads one magazine. */
class MagazineReaderActivity : Activity() {

    private lateinit var store: MagazineStore
    private lateinit var prefs: Prefs
    private lateinit var flipView: PageFlipView
    private lateinit var indicator: TextView
    private lateinit var hint: TextView
    private var magazine: Magazine? = null
    private val handler = Handler(Looper.getMainLooper())
    private val loader: ExecutorService = Executors.newFixedThreadPool(2)
    private val cache = object : LruCache<Int, Bitmap>(40 * 1024 * 1024) {
        override fun sizeOf(key: Int, value: Bitmap): Int = value.byteCount
    }
    private val loading = HashSet<Int>()
    private val failed = HashSet<Int>()
    private var aspectSet = false
    private var autoTurnOn = false
    private val hideIndicator = Runnable { indicator.animate().alpha(0f).setDuration(600).start() }
    private val hideHint = Runnable { hint.animate().alpha(0f).setDuration(600).start() }
    private val autoTurn = Runnable {
        if (flipView.flip(1)) scheduleAutoTurn() else autoTurnOn = false
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = MagazineStore(this)
        prefs = Prefs(this)
        val id = intent.getStringExtra(EXTRA_ID)
        if (id == null) {
            finish()
            return
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val root = FrameLayout(this)
        flipView = PageFlipView(this, { i -> page(i) }, { i -> failed.contains(i) })
        root.addView(flipView, FrameLayout.LayoutParams(MATCH, MATCH))
        indicator = label(16f)
        val indicatorParams = FrameLayout.LayoutParams(WRAP, WRAP, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL)
        indicatorParams.bottomMargin = dp(10)
        root.addView(indicator, indicatorParams)
        hint = label(17f)
        val hintParams = FrameLayout.LayoutParams(WRAP, WRAP, Gravity.TOP or Gravity.CENTER_HORIZONTAL)
        hintParams.topMargin = dp(10)
        root.addView(hint, hintParams)
        setContentView(root)

        flipView.onSpreadChanged = { s ->
            store.setLastSpread(id, s)
            showIndicator()
            prefetch()
        }

        val known = store.all().firstOrNull { it.id == id }
        if (known != null && known.pages > 0) {
            start(known)
        } else {
            showHint("Opening…", 30000)
            loader.execute {
                var error: String? = null
                val found = try {
                    Archive.lookup(id)
                } catch (e: MagazineUnavailable) {
                    error = e.message
                    null
                } catch (e: Exception) {
                    error = "Couldn't reach archive.org. Check the internet connection."
                    null
                }
                handler.post {
                    if (isFinishing) return@post
                    if (found != null) {
                        store.add(found)
                        start(found)
                    } else {
                        Toast.makeText(this, error ?: "Couldn't open that magazine", Toast.LENGTH_LONG).show()
                        finish()
                    }
                }
            }
        }
    }

    private fun label(size: Float): TextView {
        val tv = TextView(this)
        tv.textSize = size
        tv.setTextColor(Color.WHITE)
        tv.setBackgroundColor(0xAA000000.toInt())
        tv.setPadding(dp(16), dp(6), dp(16), dp(6))
        tv.alpha = 0f
        return tv
    }

    private fun start(m: Magazine) {
        magazine = m
        flipView.pageCount = m.pages
        flipView.setSpread(store.lastSpread(m.id))
        showHint("◀ ▶  turn pages     ▲ ▼  jump 10 pages     OK  zoom     ⏯  auto page turn     BACK  library", 7000)
        autoTurnOn = prefs.magazineAutoTurn > 0
        scheduleAutoTurn()
    }

    // ---------- Page loading ----------

    private fun page(i: Int): Bitmap? {
        if (i < 0) return null
        val cached = cache.get(i)
        if (cached != null) return cached
        request(i)
        return null
    }

    private fun request(i: Int) {
        val m = magazine ?: return
        if (i < 0 || i >= m.pages || failed.contains(i) || !loading.add(i)) return
        val id = m.id
        loader.execute {
            val bitmap = PageImages.load(this, Archive.pageUrl(id, i, PAGE_WIDTH), PAGE_WIDTH, true)
            handler.post {
                loading.remove(i)
                if (isFinishing) return@post
                if (bitmap != null) {
                    cache.put(i, bitmap)
                    if (!aspectSet && bitmap.height > 0) {
                        aspectSet = true
                        flipView.aspect = bitmap.width.toFloat() / bitmap.height
                    }
                } else {
                    failed.add(i)
                }
                flipView.invalidate()
            }
        }
    }

    /** Loads the pages you're looking at first, then the next few, so turns are instant. */
    private fun prefetch() {
        val s = flipView.spread
        for (k in listOf(s, s + 1, s + 2, s - 1, s + 3)) {
            request(flipView.leftOf(k))
            request(flipView.rightOf(k))
        }
    }

    // ---------- Display ----------

    private fun showIndicator() {
        val m = magazine ?: return
        val s = flipView.spread
        val l = flipView.leftOf(s)
        val r = flipView.rightOf(s)
        val pages = if (l >= 0 && r >= 0) "Pages " + (l + 1) + "–" + (r + 1) else "Page " + (max(l, r) + 1)
        indicator.text = m.title + "     ·     " + pages + " of " + m.pages
        indicator.animate().cancel()
        indicator.alpha = 1f
        handler.removeCallbacks(hideIndicator)
        handler.postDelayed(hideIndicator, 3000)
    }

    private fun showHint(text: String, millis: Long) {
        hint.text = text
        hint.animate().cancel()
        hint.alpha = 1f
        handler.removeCallbacks(hideHint)
        handler.postDelayed(hideHint, millis)
    }

    private fun scheduleAutoTurn() {
        handler.removeCallbacks(autoTurn)
        if (!autoTurnOn) return
        val seconds = if (prefs.magazineAutoTurn > 0) prefs.magazineAutoTurn else 20
        handler.postDelayed(autoTurn, seconds * 1000L)
    }

    // ---------- Remote control ----------

    private fun isOk(keyCode: Int) =
        keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER ||
            keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (magazine == null) return super.onKeyDown(keyCode, event)
        scheduleAutoTurn()
        if (flipView.zoomed) {
            when {
                keyCode == KeyEvent.KEYCODE_DPAD_LEFT -> flipView.pan(-1, 0)
                keyCode == KeyEvent.KEYCODE_DPAD_RIGHT -> flipView.pan(1, 0)
                keyCode == KeyEvent.KEYCODE_DPAD_UP -> flipView.pan(0, -1)
                keyCode == KeyEvent.KEYCODE_DPAD_DOWN -> flipView.pan(0, 1)
                isOk(keyCode) || keyCode == KeyEvent.KEYCODE_BACK -> {
                    if (event.repeatCount == 0) flipView.setZoom(false)
                }
                else -> return super.onKeyDown(keyCode, event)
            }
            return true
        }
        when {
            keyCode == KeyEvent.KEYCODE_DPAD_RIGHT || keyCode == KeyEvent.KEYCODE_MEDIA_NEXT ||
                keyCode == KeyEvent.KEYCODE_PAGE_DOWN || keyCode == KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> flipView.flip(1)
            keyCode == KeyEvent.KEYCODE_DPAD_LEFT || keyCode == KeyEvent.KEYCODE_MEDIA_PREVIOUS ||
                keyCode == KeyEvent.KEYCODE_PAGE_UP || keyCode == KeyEvent.KEYCODE_MEDIA_REWIND -> flipView.flip(-1)
            keyCode == KeyEvent.KEYCODE_DPAD_UP -> {
                if (event.repeatCount == 0) flipView.jump(-5)
            }
            keyCode == KeyEvent.KEYCODE_DPAD_DOWN -> {
                if (event.repeatCount == 0) flipView.jump(5)
            }
            isOk(keyCode) -> {
                if (event.repeatCount == 0) {
                    flipView.setZoom(true)
                    showHint("◀ ▶ ▲ ▼  move around     OK or BACK  zoom out", 3000)
                }
            }
            keyCode == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE || keyCode == KeyEvent.KEYCODE_MEDIA_PLAY ||
                keyCode == KeyEvent.KEYCODE_MEDIA_PAUSE -> {
                autoTurnOn = !autoTurnOn
                scheduleAutoTurn()
                showHint(if (autoTurnOn) "Auto page turn on" else "Auto page turn off", 2500)
            }
            else -> return super.onKeyDown(keyCode, event)
        }
        return true
    }

    override fun onPause() {
        super.onPause()
        handler.removeCallbacks(autoTurn)
    }

    override fun onResume() {
        super.onResume()
        if (magazine != null) scheduleAutoTurn()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        loader.shutdownNow()
        super.onDestroy()
    }

    companion object {
        const val EXTRA_ID = "id"
        private const val PAGE_WIDTH = 1200
    }
}
