package com.projectorhome.launcher

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.text.TextUtils
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import java.io.File
import java.text.DateFormat
import java.util.Date
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sign
import kotlin.math.sin

/** One game on the shelf. */
class ShelfGame(val file: File, val title: String) {
    var art: Bitmap? = null
    var spine: Bitmap? = null
    var artRequested = false
}

/**
 * A shelf of 3D cassette cases. The selected case faces you; the rest fan out
 * to the sides showing their spines, with reflections on a glossy floor.
 */
class CaseShelfView(context: Context, private val system: RetroSystem) : View(context) {

    var games: List<ShelfGame> = emptyList()
    var onSelectionChanged: ((Int) -> Unit)? = null
    var needArt: ((ShelfGame) -> Unit)? = null

    var selected = 0
        private set

    private var position = 0f
    private var lastFrame = 0L
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val shadePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val matrix = Matrix()
    private val path = Path()
    private val src = FloatArray(8)
    private val dst = FloatArray(8)
    private val pts = FloatArray(24)
    private var placeholder: Bitmap? = null

    fun select(index: Int, animate: Boolean) {
        if (games.isEmpty()) return
        selected = index.coerceIn(0, games.size - 1)
        if (!animate) position = selected.toFloat()
        lastFrame = 0L
        invalidate()
        onSelectionChanged?.invoke(selected)
    }

    fun move(delta: Int) = select(selected + delta, animate = true)

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        drawBackdrop(canvas)
        if (games.isEmpty()) return

        // Glide smoothly towards the selected case.
        val now = SystemClock.uptimeMillis()
        val dt = if (lastFrame == 0L) 0.016f else ((now - lastFrame) / 1000f).coerceIn(0f, 0.05f)
        lastFrame = now
        position += (selected - position) * min(1f, dt * 9f)
        if (abs(selected - position) < 0.002f) position = selected.toFloat()

        val h = height.toFloat()
        val w = width.toFloat()
        val caseH = h * 0.50f
        val caseW = caseH * 0.64f
        val caseD = caseH * 0.17f
        val cx = w / 2f
        val cy = h * 0.40f
        val near = caseW * 1.0f
        val far = caseW * 0.42f

        // Which cases are on screen, drawn from the furthest to the nearest.
        val first = max(0, (position - 6).toInt())
        val last = min(games.size - 1, (position + 6).toInt())
        val order = (first..last).sortedByDescending { abs(it - position) }

        // Reflections first, then fade them into the floor, then the cases themselves.
        for (i in order) drawCase(canvas, i, cx, cy, caseW, caseH, caseD, near, far, reflection = true)
        val floor = cy + caseH / 2f
        shadePaint.shader = LinearGradient(0f, floor, 0f, floor + caseH * 0.55f, 0x55000000, backdropBottom(), Shader.TileMode.CLAMP)
        canvas.drawRect(0f, floor, w, h, shadePaint)
        shadePaint.shader = null
        for (i in order) drawCase(canvas, i, cx, cy, caseW, caseH, caseD, near, far, reflection = false)

        if (position != selected.toFloat()) postInvalidateOnAnimation()
    }

    private fun backdropBottom(): Int = if (system.id == "spectrum") 0xFF000000.toInt() else 0xFF14191C.toInt()

    private fun drawBackdrop(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (system.id == "spectrum") {
            paint.shader = LinearGradient(0f, 0f, 0f, h, 0xFF1A1A1A.toInt(), backdropBottom(), Shader.TileMode.CLAMP)
            canvas.drawRect(0f, 0f, w, h, paint)
            paint.shader = null
            // Rainbow stripes in the corner
            val stripes = intArrayOf(0xFFE53935.toInt(), 0xFFFDD835.toInt(), 0xFF43A047.toInt(), 0xFF00ACC1.toInt())
            val sw = w * 0.025f
            for (i in stripes.indices) {
                path.reset()
                val x = w * 0.80f + i * sw
                path.moveTo(x, h)
                path.lineTo(x + sw, h)
                path.lineTo(x + sw + h * 0.25f, h * 0.75f)
                path.lineTo(x + h * 0.25f, h * 0.75f)
                path.close()
                paint.color = stripes[i]
                canvas.drawPath(path, paint)
            }
        } else {
            paint.shader = LinearGradient(0f, 0f, 0f, h, 0xFF37474F.toInt(), backdropBottom(), Shader.TileMode.CLAMP)
            canvas.drawRect(0f, 0f, w, h, paint)
            paint.shader = null
            paint.color = 0x2290A4AE
            var y = h * 0.1f
            while (y < h * 0.5f) {
                canvas.drawRect(0f, y, w, y + 2f, paint)
                y += h * 0.03f
            }
        }
    }

    private fun drawCase(
        canvas: Canvas, index: Int, cx: Float, cy: Float,
        caseW: Float, caseH: Float, caseD: Float, near: Float, far: Float, reflection: Boolean
    ) {
        val game = games[index]
        val d = index - position
        val ad = abs(d)
        if (ad > 6f) return
        val side = sign(d)
        val offset = if (ad <= 1f) d * near else side * (near + (ad - 1f) * far)
        val angle = Math.toRadians((-d.coerceIn(-1f, 1f) * 62f).toDouble())
        val scale = 1f - 0.12f * min(ad, 1f) - 0.03f * max(0f, ad - 1f)
        val hw = caseW / 2f * scale
        val hh = caseH / 2f * scale
        val hd = caseD / 2f * scale
        val centreX = cx + offset
        val centreY = cy + (caseH / 2f - hh) // keep every case standing on the floor
        val focal = caseH * 3f
        val cosA = cos(angle).toFloat()
        val sinA = sin(angle).toFloat()

        // Project a corner of the case (x, y, z around its centre) onto the screen.
        fun project(x: Float, y: Float, z: Float, out: FloatArray, at: Int) {
            val yy = if (reflection) 2f * hh - y else y // mirror in the floor
            val xr = x * cosA + z * sinA
            val zr = -x * sinA + z * cosA
            val f = focal / (focal + zr)
            out[at] = centreX + xr * f
            out[at + 1] = centreY + yy * f
        }

        if (game.art == null && !game.artRequested) {
            game.artRequested = true
            needArt?.invoke(game)
        }
        val art = game.art ?: placeholderBitmap()
        val spine = game.spine
        val alpha = if (reflection) 70 else 255

        // The spine (side of the case) that faces the viewer.
        if (spine != null && abs(sinA) > 0.02f) {
            if (sinA < 0f) {
                project(-hw, -hh, hd, dst, 0)
                project(-hw, -hh, -hd, dst, 2)
                project(-hw, hh, -hd, dst, 4)
                project(-hw, hh, hd, dst, 6)
            } else {
                project(hw, -hh, -hd, dst, 0)
                project(hw, -hh, hd, dst, 2)
                project(hw, hh, hd, dst, 4)
                project(hw, hh, -hd, dst, 6)
            }
            drawQuad(canvas, spine, alpha, shade = 0.35f)
        }

        // The front: the inlay picture behind clear plastic.
        project(-hw, -hh, -hd, dst, 0)
        project(hw, -hh, -hd, dst, 2)
        project(hw, hh, -hd, dst, 4)
        project(-hw, hh, -hd, dst, 6)
        drawQuad(canvas, art, alpha, shade = abs(sinA) * 0.45f)

        if (!reflection) {
            // Plastic sheen and case edge.
            path.reset()
            path.moveTo(dst[0], dst[1])
            path.lineTo(dst[2], dst[3])
            path.lineTo(dst[4], dst[5])
            path.lineTo(dst[6], dst[7])
            path.close()
            shadePaint.style = Paint.Style.FILL
            shadePaint.shader = LinearGradient(dst[0], dst[1], dst[4], dst[5], 0x40FFFFFF, 0x05FFFFFF, Shader.TileMode.CLAMP)
            canvas.drawPath(path, shadePaint)
            shadePaint.shader = null
            shadePaint.style = Paint.Style.STROKE
            shadePaint.strokeWidth = max(2f, hw * 0.025f)
            shadePaint.color = if (index == selected && ad < 0.5f) 0xCCFFFFFF.toInt() else 0x88000000.toInt()
            canvas.drawPath(path, shadePaint)
            shadePaint.style = Paint.Style.FILL
        }
    }

    private fun drawQuad(canvas: Canvas, bitmap: Bitmap, alpha: Int, shade: Float) {
        val bw = bitmap.width.toFloat()
        val bh = bitmap.height.toFloat()
        src[0] = 0f; src[1] = 0f
        src[2] = bw; src[3] = 0f
        src[4] = bw; src[5] = bh
        src[6] = 0f; src[7] = bh
        if (!matrix.setPolyToPoly(src, 0, dst, 0, 4)) return
        paint.alpha = alpha
        canvas.drawBitmap(bitmap, matrix, paint)
        paint.alpha = 255
        if (shade > 0.01f) {
            path.reset()
            path.moveTo(dst[0], dst[1])
            path.lineTo(dst[2], dst[3])
            path.lineTo(dst[4], dst[5])
            path.lineTo(dst[6], dst[7])
            path.close()
            shadePaint.style = Paint.Style.FILL
            shadePaint.color = Color.argb((shade.coerceIn(0f, 1f) * 200f * alpha / 255f).toInt(), 0, 0, 0)
            canvas.drawPath(path, shadePaint)
        }
    }

    private fun placeholderBitmap(): Bitmap {
        val existing = placeholder
        if (existing != null) return existing
        val bitmap = Bitmap.createBitmap(64, 100, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(0xFF2B2B2B.toInt())
        placeholder = bitmap
        return bitmap
    }
}

/** The game picker for one machine. */
class GamePickerActivity : Activity() {

    private lateinit var system: RetroSystem
    private lateinit var shelf: CaseShelfView
    private lateinit var titleView: TextView
    private lateinit var detailView: TextView
    private lateinit var emptyView: TextView
    private val handler = Handler(Looper.getMainLooper())
    private val executor: ExecutorService = Executors.newFixedThreadPool(2)
    private var games: List<ShelfGame> = emptyList()
    private var signature = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val found = Retro.byId(intent.getStringExtra(EXTRA_SYSTEM))
        if (found == null) {
            finish()
            return
        }
        system = found

        val root = FrameLayout(this)
        shelf = CaseShelfView(this, system)
        root.addView(shelf, FrameLayout.LayoutParams(MATCH, MATCH))

        val header = text(30f)
        header.text = system.name
        val headerParams = FrameLayout.LayoutParams(WRAP, WRAP, Gravity.TOP or Gravity.START)
        headerParams.setMargins(dp(48), dp(28), 0, 0)
        root.addView(header, headerParams)

        val info = LinearLayout(this)
        info.orientation = LinearLayout.VERTICAL
        info.gravity = Gravity.CENTER_HORIZONTAL
        titleView = text(30f)
        titleView.gravity = Gravity.CENTER
        titleView.maxLines = 1
        titleView.ellipsize = TextUtils.TruncateAt.END
        detailView = text(16f)
        detailView.gravity = Gravity.CENTER
        detailView.alpha = 0.8f
        info.addView(titleView, LinearLayout.LayoutParams(MATCH, WRAP))
        info.addView(detailView, LinearLayout.LayoutParams(MATCH, WRAP))
        val infoParams = FrameLayout.LayoutParams(MATCH, WRAP, Gravity.BOTTOM)
        infoParams.setMargins(dp(48), 0, dp(48), dp(36))
        root.addView(info, infoParams)

        emptyView = text(20f)
        emptyView.gravity = Gravity.CENTER
        emptyView.visibility = View.GONE
        val emptyParams = FrameLayout.LayoutParams(MATCH, WRAP, Gravity.CENTER)
        emptyParams.setMargins(dp(80), 0, dp(80), 0)
        root.addView(emptyView, emptyParams)

        setContentView(root)
        shelf.onSelectionChanged = { i -> showDetails(i) }
        shelf.needArt = { game -> loadArt(game) }
    }

    override fun onResume() {
        super.onResume()
        Transfer.listener = { kind -> if (kind == "games") loadGames() }
        loadGames()
    }

    override fun onPause() {
        super.onPause()
        Transfer.listener = null
    }

    override fun onDestroy() {
        executor.shutdownNow()
        super.onDestroy()
    }

    private fun text(size: Float): TextView {
        val tv = TextView(this)
        tv.textSize = size
        tv.setTextColor(Color.WHITE)
        tv.setShadowLayer(8f, 0f, 2f, Color.BLACK)
        return tv
    }

    private fun prefs() = getSharedPreferences("retro", Context.MODE_PRIVATE)

    private fun loadGames() {
        val files = Retro.games(system)
        val sig = files.joinToString("|") { it.name + ":" + it.lastModified() }
        if (sig == signature) return
        signature = sig
        val keep = games.associateBy { it.file.name }
        games = files.map { f -> keep[f.name] ?: ShelfGame(f, Retro.displayName(f)) }
        val spineHeight = (resources.displayMetrics.heightPixels * 0.5f).toInt().coerceIn(200, 600)
        for (g in games) if (g.spine == null) g.spine = GameArt.spine(system, g.title, spineHeight)
        shelf.games = games

        if (games.isEmpty()) {
            val address = Transfer.address()
            emptyView.text = "No " + system.name + " games yet.\n\n" +
                (if (address != null) "On your phone, open $address → Games → " + system.name + ", and upload game files."
                else "Turn on Wi-Fi transfer in Launcher settings, then upload games from your phone.") +
                "\n\nGame files: " + system.gameExtensions.sorted().joinToString(", ") { "." + it }
            emptyView.visibility = View.VISIBLE
            titleView.text = ""
            detailView.text = ""
        } else {
            emptyView.visibility = View.GONE
            val last = prefs().getString("last_" + system.id, null)
            val start = games.indexOfFirst { it.file.name == last }.let { if (it < 0) 0 else it }
            shelf.select(if (shelf.selected in games.indices && signature.isNotEmpty() && keep.isNotEmpty()) shelf.selected else start, animate = false)
            shelf.requestFocus()
        }
        shelf.invalidate()
    }

    private fun loadArt(game: ShelfGame) {
        val maxW = (resources.displayMetrics.heightPixels * 0.35f).toInt().coerceIn(200, 600)
        executor.execute {
            val art = GameArt.load(this, system, game.file, maxW)
                ?: GameArt.generated(system, game.title, maxW, (maxW / 0.64f).toInt())
            handler.post {
                game.art = art
                shelf.invalidate()
            }
        }
    }

    private fun showDetails(i: Int) {
        val game = games.getOrNull(i) ?: return
        titleView.text = game.title
        val played = prefs().getLong("played_" + system.id + "_" + game.file.name, 0L)
        val when_ = if (played > 0) "Last played " + DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(played)) else "Not played yet"
        detailView.text = game.file.name + "      ·      " + when_ + "      ·      " + (i + 1) + " of " + games.size
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (games.isEmpty()) return super.onKeyDown(keyCode, event)
        when (keyCode) {
            KeyEvent.KEYCODE_DPAD_LEFT -> shelf.move(-1)
            KeyEvent.KEYCODE_DPAD_RIGHT -> shelf.move(1)
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_PAGE_UP -> shelf.move(-5)
            KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_PAGE_DOWN -> shelf.move(5)
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER,
            KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_BUTTON_START -> {
                if (event.repeatCount == 0) play()
            }
            else -> return super.onKeyDown(keyCode, event)
        }
        return true
    }

    private fun play() {
        val game = games.getOrNull(shelf.selected) ?: return
        prefs().edit()
            .putString("last_" + system.id, game.file.name)
            .putLong("played_" + system.id + "_" + game.file.name, System.currentTimeMillis())
            .apply()
        val error = Retro.launch(this, system, game.file)
        if (error != null) Toast.makeText(this, error, Toast.LENGTH_LONG).show()
        showDetails(shelf.selected)
    }

    companion object {
        const val EXTRA_SYSTEM = "system"
    }
}
