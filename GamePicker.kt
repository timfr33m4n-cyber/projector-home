package com.projectorhome.launcher

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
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
import android.widget.HorizontalScrollView
import android.widget.ImageView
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
 * A shelf of 3D game boxes in the machine's own style. The selected box faces you;
 * the rest fan out to the sides showing their spines, with reflections on a glossy floor.
 */
class CaseShelfView(context: Context, private val system: RetroSystem) : View(context) {

    var games: List<ShelfGame> = emptyList()
    var onSelectionChanged: ((Int) -> Unit)? = null
    var needArt: ((ShelfGame) -> Unit)? = null

    var selected = 0
        private set

    private var position = 0f
    private var lastFrame = 0L
    private var backdrop: Bitmap? = null
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val shadePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val matrix = Matrix()
    private val path = Path()
    private val src = FloatArray(8)
    private val dst = FloatArray(8)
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

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        backdrop = null
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (width == 0 || height == 0) return
        val bg = backdrop ?: buildBackdrop().also { backdrop = it }
        canvas.drawBitmap(bg, 0f, 0f, null)
        if (games.isEmpty()) return

        // Glide smoothly towards the selected box.
        val now = SystemClock.uptimeMillis()
        val dt = if (lastFrame == 0L) 0.016f else ((now - lastFrame) / 1000f).coerceIn(0f, 0.05f)
        lastFrame = now
        position += (selected - position) * min(1f, dt * 9f)
        if (abs(selected - position) < 0.002f) position = selected.toFloat()

        val h = height.toFloat()
        val w = width.toFloat()
        val aspect = system.caseAspect
        var caseH = h * 0.50f
        var caseW = caseH * aspect
        if (caseW > w * 0.34f) {
            caseW = w * 0.34f
            caseH = caseW / aspect
        }
        val caseD = caseH * system.caseDepth
        val cx = w / 2f
        val cy = h * 0.40f
        val near = caseW * (if (aspect > 1f) 0.92f else 1.0f)
        val far = caseW * (if (aspect > 1f) 0.30f else 0.42f)

        // Which boxes are on screen, drawn from the furthest to the nearest.
        val first = max(0, (position - 6).toInt())
        val last = min(games.size - 1, (position + 6).toInt())
        val order = (first..last).sortedByDescending { abs(it - position) }

        // Reflections first, then fade them into the floor, then the boxes themselves.
        for (i in order) drawCase(canvas, i, cx, cy, caseW, caseH, caseD, near, far, reflection = true)
        val floor = cy + caseH / 2f
        shadePaint.shader = LinearGradient(0f, floor, 0f, floor + caseH * 0.55f, 0x55000000, floorColour(), Shader.TileMode.CLAMP)
        canvas.drawRect(0f, floor, w, floor + caseH * 0.55f, shadePaint)
        shadePaint.shader = null
        for (i in order) drawCase(canvas, i, cx, cy, caseW, caseH, caseD, near, far, reflection = false)

        if (position != selected.toFloat()) postInvalidateOnAnimation()
    }

    private fun gradientTop(): Int = when (system.id) {
        "spectrum" -> 0xFF1A1A1A.toInt()
        "c16" -> 0xFF37474F.toInt()
        "megadrive" -> 0xFF2A0C0C.toInt()
        "arcade" -> 0xFF38006B.toInt()
        else -> 0xFF3A3550.toInt()
    }

    private fun floorColour(): Int = when (system.id) {
        "spectrum" -> 0xCC000000.toInt()
        "c16" -> 0xCC14191C.toInt()
        "megadrive" -> 0xCC050505.toInt()
        "arcade" -> 0xCC07000E.toInt()
        else -> 0xCC15131F.toInt()
    }

    /** The background is drawn once and reused: gradient, machine artwork, decorations. */
    private fun buildBackdrop(): Bitmap {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val c = Canvas(bitmap)
        val w = width.toFloat()
        val h = height.toFloat()
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = LinearGradient(0f, 0f, 0f, h, gradientTop(), floorColour() or 0xFF000000.toInt(), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w, h, p)
        p.shader = null

        if (system.id == "spectrum") {
            val stripes = intArrayOf(0xFFE53935.toInt(), 0xFFFDD835.toInt(), 0xFF43A047.toInt(), 0xFF00ACC1.toInt())
            val sw = w * 0.022f
            for (i in stripes.indices) {
                val stripe = Path()
                val x = w * 0.02f + i * sw
                stripe.moveTo(x, h)
                stripe.lineTo(x + sw, h)
                stripe.lineTo(x + sw + h * 0.22f, h * 0.78f)
                stripe.lineTo(x + h * 0.22f, h * 0.78f)
                stripe.close()
                p.color = stripes[i]
                p.alpha = 150
                c.drawPath(stripe, p)
            }
            p.alpha = 255
        } else if (system.id == "arcade") {
            // Neon lines across the top, like a cabinet's side art.
            val neon = intArrayOf(0x55FF4081, 0x4400E5FF, 0x33FFC107)
            for (i in neon.indices) {
                p.color = neon[i]
                val y = h * (0.06f + i * 0.025f)
                c.drawRect(0f, y, w, y + h * 0.008f, p)
            }
        } else if (system.id == "c16") {
            p.color = 0x2290A4AE
            var y = h * 0.08f
            while (y < h * 0.45f) {
                c.drawRect(0f, y, w, y + 2f, p)
                y += h * 0.03f
            }
        }

        // The machine itself, large and dimmed in the lower right.
        val art = if (system.id == "megadrive" || system.id == "snes" || system.id == "arcade") {
            RectF(w * 0.50f, h * 0.50f, w * 0.99f, h * 0.97f)
        } else {
            RectF(w * 0.56f, h * 0.56f, w * 0.99f, h * 0.97f)
        }
        @Suppress("DEPRECATION")
        val layer = c.saveLayerAlpha(art.left, art.top, art.right, art.bottom, 105, Canvas.ALL_SAVE_FLAG)
        MachineArt.scene(c, system, art)
        c.restoreToCount(layer)
        return bitmap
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
        val centreY = cy + (caseH / 2f - hh) // every box stands on the floor
        val focal = caseH * 3f
        val cosA = cos(angle).toFloat()
        val sinA = sin(angle).toFloat()

        // Project a corner of the box (x, y, z around its centre) onto the screen.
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

        // The spine (side of the box) that faces the viewer.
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

        // The front cover.
        project(-hw, -hh, -hd, dst, 0)
        project(hw, -hh, -hd, dst, 2)
        project(hw, hh, -hd, dst, 4)
        project(-hw, hh, -hd, dst, 6)
        drawQuad(canvas, art, alpha, shade = abs(sinA) * 0.45f)

        if (!reflection) finishFront(canvas, hw, index == selected && ad < 0.5f)
    }

    /** The finish of each kind of box: plastic sheen, clamshell frame, or matte card. */
    private fun finishFront(canvas: Canvas, hw: Float, isSelected: Boolean) {
        path.reset()
        path.moveTo(dst[0], dst[1])
        path.lineTo(dst[2], dst[3])
        path.lineTo(dst[4], dst[5])
        path.lineTo(dst[6], dst[7])
        path.close()
        when (system.style) {
            CaseStyle.TAPE, CaseStyle.CLAMSHELL -> {
                val sheen = if (system.style == CaseStyle.CLAMSHELL) 0x50FFFFFF else 0x40FFFFFF
                shadePaint.style = Paint.Style.FILL
                shadePaint.shader = LinearGradient(dst[0], dst[1], dst[4], dst[5], sheen, 0x05FFFFFF, Shader.TileMode.CLAMP)
                canvas.drawPath(path, shadePaint)
                shadePaint.shader = null
                if (system.style == CaseStyle.CLAMSHELL) {
                    // The black plastic frame around the cover.
                    shadePaint.style = Paint.Style.STROKE
                    shadePaint.strokeWidth = max(3f, hw * 0.07f)
                    shadePaint.color = 0xFF0A0A0A.toInt()
                    canvas.drawPath(path, shadePaint)
                }
            }
            CaseStyle.FLYER -> {
                // Glossy printed paper.
                shadePaint.style = Paint.Style.FILL
                shadePaint.shader = LinearGradient(dst[0], dst[1], dst[4], dst[5], 0x30FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP)
                canvas.drawPath(path, shadePaint)
                shadePaint.shader = null
            }
            CaseStyle.CARDBOARD -> {
                shadePaint.style = Paint.Style.FILL
                shadePaint.shader = LinearGradient(dst[0], dst[1], dst[6], dst[7], 0x00000000, 0x22000000, Shader.TileMode.CLAMP)
                canvas.drawPath(path, shadePaint)
                shadePaint.shader = null
            }
        }
        shadePaint.style = Paint.Style.STROKE
        shadePaint.strokeWidth = max(2f, hw * 0.022f)
        shadePaint.color = if (isSelected) 0xCCFFFFFF.toInt() else 0x88000000.toInt()
        canvas.drawPath(path, shadePaint)
        shadePaint.style = Paint.Style.FILL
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
        val bitmap = Bitmap.createBitmap(64, (64 / system.caseAspect).toInt().coerceAtLeast(8), Bitmap.Config.ARGB_8888)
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
    private var longPressed = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val found = Retro.byId(intent.getStringExtra(EXTRA_SYSTEM))
        if (found == null) {
            finish()
            return
        }
        system = found
        GameArt.resetIfOld(this)

        val root = FrameLayout(this)
        shelf = CaseShelfView(this, system)
        root.addView(shelf, FrameLayout.LayoutParams(MATCH, MATCH))

        val header = text(30f)
        header.text = system.name
        val headerParams = FrameLayout.LayoutParams(WRAP, WRAP, Gravity.TOP or Gravity.START)
        headerParams.setMargins(dp(48), dp(28), 0, 0)
        root.addView(header, headerParams)

        val help = text(14f)
        help.alpha = 0.7f
        help.text = "◀ ▶  browse      ▲ ▼  jump 5      OK  play      hold OK  " +
            (if (system.id == "arcade") "cover / emulator" else "choose cover")
        val helpParams = FrameLayout.LayoutParams(WRAP, WRAP, Gravity.TOP or Gravity.END)
        helpParams.setMargins(0, dp(36), dp(48), 0)
        root.addView(help, helpParams)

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

        // Arcade: fetch the list of full game names once, then show the proper titles.
        if (system.id == "arcade") {
            executor.execute {
                if (ArcadeNames.ensure(this)) {
                    handler.post {
                        if (!isFinishing) {
                            signature = ""
                            games = emptyList()
                            loadGames()
                        }
                    }
                }
            }
        }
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

    private fun artWidth(): Int = (resources.displayMetrics.heightPixels * 0.35f * max(1f, system.caseAspect)).toInt().coerceIn(200, 700)

    private fun loadGames() {
        val files = Retro.games(system).sortedBy { Retro.title(this, system, it).lowercase() }
        val sig = files.joinToString("|") { it.name + ":" + it.lastModified() } + "#" +
            files.joinToString("|") { (GameArt.ownArt(it)?.lastModified() ?: 0L).toString() }
        if (sig == signature) return
        val firstLoad = signature.isEmpty()
        signature = sig
        val keep = games.associateBy { it.file.name }
        games = files.map { f ->
            val existing = keep[f.name]
            if (existing != null && GameArt.ownArt(f) == null) existing else ShelfGame(f, Retro.title(this, system, f))
        }
        val spineHeight = (resources.displayMetrics.heightPixels * 0.5f).toInt().coerceIn(200, 600)
        for (g in games) if (g.spine == null) g.spine = GameArt.spine(system, g.title, spineHeight)
        shelf.games = games

        if (games.isEmpty()) {
            val address = Transfer.address()
            emptyView.text = "No " + system.name + " games yet.\n\n" +
                (if (address != null) "On your phone, open $address → Games → " + system.name + ", and upload game files."
                else "Turn on Wi-Fi transfer in Launcher settings, then upload games from your phone.") +
                "\n\nGame files: " + system.gameExtensions.sorted().joinToString(", ") { "." + it } +
                arcadeNote()
            emptyView.visibility = View.VISIBLE
            titleView.text = ""
            detailView.text = ""
        } else {
            emptyView.visibility = View.GONE
            val start = if (firstLoad) {
                val last = prefs().getString("last_" + system.id, null)
                games.indexOfFirst { it.file.name == last }.let { if (it < 0) 0 else it }
            } else {
                shelf.selected
            }
            shelf.select(start, animate = false)
            shelf.requestFocus()
        }
        shelf.invalidate()
    }

    private fun arcadeNote(): String {
        if (system.id != "arcade") return ""
        return "\n\nArcade games are zips from a FinalBurn Neo romset, e.g. pacman.zip or sf2.zip. Don't rename or unzip them. " +
            "Neo Geo games also need neogeo.zip uploaded with them."
    }

    /** Arcade only: hold OK offers covers or the other emulator. */
    private fun gameMenu() {
        if (system.id != "arcade") {
            chooseCover()
            return
        }
        val game = games.getOrNull(shelf.selected) ?: return
        val current = Retro.coreFor(this, system, game.file)
        val items = ArrayList<String>()
        items.add("Choose cover")
        for ((core, label) in Retro.ARCADE_CORES) {
            items.add("Play with " + label + (if (core == current) "   ✓" else ""))
        }
        AlertDialog.Builder(this, DIALOG_THEME)
            .setTitle(game.title)
            .setItems(items.toTypedArray()) { _, which ->
                if (which == 0) {
                    chooseCover()
                } else {
                    Retro.setCore(this, system, game.file, Retro.ARCADE_CORES[which - 1].first)
                    play()
                }
            }
            .show()
    }

    private fun loadArt(game: ShelfGame) {
        val maxW = artWidth()
        executor.execute {
            val cover = GameArt.load(this, system, game.file, maxW)
            val front = cover?.front ?: GameArt.generated(system, game.title, maxW)
            handler.post {
                game.art = front
                // Use the real spine from the scanned inlay when there is one.
                if (cover?.spine != null) game.spine = cover.spine
                shelf.invalidate()
            }
        }
    }

    private fun showDetails(i: Int) {
        val game = games.getOrNull(i) ?: return
        titleView.text = game.title
        val played = prefs().getLong("played_" + system.id + "_" + game.file.name, 0L)
        val lastPlayed = if (played > 0) "Last played " + DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(played)) else "Not played yet"
        val emulator = if (system.id == "arcade") "      ·      " + Retro.coreLabel(Retro.coreFor(this, system, game.file)) else ""
        detailView.text = game.file.name + "      ·      " + lastPlayed + emulator + "      ·      " + (i + 1) + " of " + games.size
    }

    // ---------- Remote control ----------

    private fun isOk(keyCode: Int) =
        keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER ||
            keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER || keyCode == KeyEvent.KEYCODE_BUTTON_A

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (games.isEmpty()) return super.onKeyDown(keyCode, event)
        if (isOk(keyCode)) {
            if (event.repeatCount == 0) {
                longPressed = false
                event.startTracking()
            }
            return true
        }
        when (keyCode) {
            KeyEvent.KEYCODE_DPAD_LEFT -> shelf.move(-1)
            KeyEvent.KEYCODE_DPAD_RIGHT -> shelf.move(1)
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_PAGE_UP -> shelf.move(-5)
            KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_PAGE_DOWN -> shelf.move(5)
            KeyEvent.KEYCODE_BUTTON_START -> {
                if (event.repeatCount == 0) play()
            }
            KeyEvent.KEYCODE_MENU -> {
                if (event.repeatCount == 0) gameMenu()
            }
            else -> return super.onKeyDown(keyCode, event)
        }
        return true
    }

    override fun onKeyLongPress(keyCode: Int, event: KeyEvent): Boolean {
        if (isOk(keyCode) && games.isNotEmpty()) {
            longPressed = true
            gameMenu()
            return true
        }
        return super.onKeyLongPress(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
        if (isOk(keyCode) && games.isNotEmpty()) {
            if (!longPressed && !event.isCanceled) play()
            longPressed = false
            return true
        }
        return super.onKeyUp(keyCode, event)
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

    // ---------- Choose cover ----------

    private fun chooseCover() {
        val game = games.getOrNull(shelf.selected) ?: return
        Toast.makeText(this, "Looking for covers…", Toast.LENGTH_SHORT).show()
        executor.execute {
            val candidates = try {
                CoverSources.all(this, system, game.file)
            } catch (e: Exception) {
                emptyList()
            }
            val folder = File(cacheDir, "art/previews").apply { mkdirs() }
            folder.listFiles()?.forEach { it.delete() }
            val previews = ArrayList<Pair<CoverCandidate, File>>()
            candidates.forEachIndexed { i, c ->
                val f = File(folder, "preview$i.img")
                if (CoverSources.download(c, f)) previews.add(c to f)
            }
            val problem = CoverSources.lastProblem
            handler.post {
                if (!isFinishing) showCoverChoices(game, previews, problem)
            }
        }
    }

    private fun showCoverChoices(game: ShelfGame, previews: List<Pair<CoverCandidate, File>>, problem: String?) {
        val hasOwn = GameArt.ownArt(game.file) != null
        val ownTip = "To use your own picture, upload it on the Wi-Fi page (Games tab) named \"" +
            game.file.nameWithoutExtension + ".jpg\"."
        val builder = AlertDialog.Builder(this, DIALOG_THEME)
            .setTitle("Choose a cover: " + game.title)
            .setNegativeButton("Cancel", null)
        if (hasOwn) {
            builder.setNeutralButton("Remove chosen cover") { _, _ ->
                executor.execute {
                    GameArt.removeOwn(this, system, game.file)
                    handler.post { refreshArt(game) }
                }
            }
        }
        if (previews.isEmpty()) {
            val why = if (problem != null) "\n\nProblem: $problem" else ""
            builder.setMessage("No covers found online for this game.$why\n\n$ownTip").show()
            return
        }

        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.setPadding(dp(16), dp(8), dp(16), dp(8))
        val thumbH = dp(200)
        val tiles = ArrayList<View>()
        for ((candidate, file) in previews) {
            val bitmap = GameArt.decode(file, dp(240)) ?: continue
            val column = LinearLayout(this)
            column.orientation = LinearLayout.VERTICAL
            column.isFocusable = true
            column.isClickable = true
            column.background = getDrawable(R.drawable.row_bg)
            column.setPadding(dp(8), dp(8), dp(8), dp(8))
            val image = ImageView(this)
            image.setImageBitmap(bitmap)
            image.adjustViewBounds = true
            image.scaleType = ImageView.ScaleType.FIT_CENTER
            column.addView(image, LinearLayout.LayoutParams(WRAP, thumbH))
            val label = TextView(this)
            label.text = candidate.label.substringBefore(":")
            label.setTextColor(Color.WHITE)
            label.textSize = 13f
            label.gravity = Gravity.CENTER
            column.addView(label, LinearLayout.LayoutParams(MATCH, WRAP))
            column.tag = candidate to file
            val lp = LinearLayout.LayoutParams(WRAP, WRAP)
            lp.marginEnd = dp(12)
            row.addView(column, lp)
            tiles.add(column)
        }
        val scroll = HorizontalScrollView(this)
        scroll.addView(row)
        val holder = LinearLayout(this)
        holder.orientation = LinearLayout.VERTICAL
        holder.addView(scroll)
        val tip = TextView(this)
        tip.text = ownTip
        tip.setTextColor(0xFFB0BEC5.toInt())
        tip.textSize = 13f
        tip.setPadding(dp(24), dp(4), dp(24), dp(8))
        holder.addView(tip)

        val dialog = builder.setView(holder).create()
        for (t in tiles) {
            t.setOnClickListener {
                @Suppress("UNCHECKED_CAST")
                val choice = t.tag as Pair<CoverCandidate, File>
                dialog.dismiss()
                executor.execute {
                    try {
                        GameArt.applyChoice(this, system, game.file, choice.second, choice.first)
                    } catch (e: Exception) {
                        handler.post { Toast.makeText(this, "Couldn't save the cover", Toast.LENGTH_LONG).show() }
                    }
                    handler.post { refreshArt(game) }
                }
            }
        }
        dialog.show()
        tiles.firstOrNull()?.requestFocus()
    }

    private fun refreshArt(game: ShelfGame) {
        game.art = null
        game.spine = null
        game.artRequested = false
        signature = ""
        loadGames()
        shelf.invalidate()
    }

    companion object {
        const val EXTRA_SYSTEM = "system"
    }
}
