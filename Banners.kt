package com.projectorhome.launcher

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.Drawable

/**
 * A bold, full-tile banner like a real TV app: bright gradient edge to edge,
 * a large drawn icon and a bold title.
 */
class IconBanner(
    private val title: String,
    private val colourTop: Int,
    private val colourBottom: Int,
    private val icon: (Canvas, RectF, Paint) -> Unit
) : Drawable() {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val area = RectF()

    override fun draw(canvas: Canvas) {
        val b = bounds
        val w = b.width().toFloat()
        val h = b.height().toFloat()
        if (w <= 0f || h <= 0f) return
        paint.reset()
        paint.isAntiAlias = true
        paint.shader = LinearGradient(
            b.left.toFloat(), b.top.toFloat(), b.right.toFloat(), b.bottom.toFloat(),
            colourTop, colourBottom, Shader.TileMode.CLAMP
        )
        canvas.drawRect(RectF(b), paint)
        paint.shader = null

        // Soft sheen across the top, like glossy app banners.
        paint.shader = LinearGradient(0f, b.top.toFloat(), 0f, b.top + h * 0.5f, 0x33FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP)
        canvas.drawRect(b.left.toFloat(), b.top.toFloat(), b.right.toFloat(), b.top + h * 0.5f, paint)
        paint.shader = null

        // Icon fills most of the tile, centred above the title.
        val iconSize = h * 0.56f
        area.set(
            b.exactCenterX() - iconSize / 2f, b.top + h * 0.08f,
            b.exactCenterX() + iconSize / 2f, b.top + h * 0.08f + iconSize
        )
        paint.reset()
        paint.isAntiAlias = true
        icon(canvas, area, paint)

        paint.reset()
        paint.isAntiAlias = true
        paint.color = Color.WHITE
        paint.textAlign = Paint.Align.CENTER
        paint.typeface = Typeface.DEFAULT_BOLD
        paint.textSize = h * 0.17f
        val textW = paint.measureText(title)
        if (textW > w * 0.92f) paint.textSize = paint.textSize * (w * 0.92f) / textW
        paint.setShadowLayer(h * 0.03f, 0f, h * 0.01f, 0x88000000.toInt())
        canvas.drawText(title, b.exactCenterX(), b.top + h * 0.90f, paint)
        paint.clearShadowLayer()
    }

    override fun setAlpha(alpha: Int) {
        paint.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        paint.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.OPAQUE
}

/** The drawn icons and colours for our own tiles. */
object Banners {

    fun radio() = IconBanner("Radio", 0xFFFF7043.toInt(), 0xFFC62828.toInt()) { c, r, p ->
        val w = r.width()
        val h = r.height()
        // Aerial
        p.color = Color.WHITE
        p.style = Paint.Style.STROKE
        p.strokeWidth = w * 0.05f
        p.strokeCap = Paint.Cap.ROUND
        c.drawLine(r.left + w * 0.30f, r.top + h * 0.30f, r.left + w * 0.72f, r.top + h * 0.02f, p)
        // Body
        p.style = Paint.Style.FILL
        p.color = 0xFFFFF3E0.toInt()
        val body = RectF(r.left, r.top + h * 0.28f, r.right, r.bottom)
        c.drawRoundRect(body, w * 0.10f, w * 0.10f, p)
        // Speaker grille
        p.color = 0xFF5D4037.toInt()
        val cx = r.left + w * 0.33f
        val cy = r.top + h * 0.64f
        c.drawCircle(cx, cy, h * 0.26f, p)
        p.color = 0xFF8D6E63.toInt()
        c.drawCircle(cx, cy, h * 0.17f, p)
        p.color = 0xFF5D4037.toInt()
        c.drawCircle(cx, cy, h * 0.07f, p)
        // Dial and knobs
        p.color = 0xFF263238.toInt()
        c.drawRoundRect(RectF(r.left + w * 0.62f, r.top + h * 0.42f, r.right - w * 0.08f, r.top + h * 0.58f), w * 0.02f, w * 0.02f, p)
        p.color = 0xFFFF7043.toInt()
        c.drawRect(r.left + w * 0.74f, r.top + h * 0.43f, r.left + w * 0.76f, r.top + h * 0.57f, p)
        p.color = 0xFF5D4037.toInt()
        c.drawCircle(r.left + w * 0.69f, r.top + h * 0.78f, h * 0.07f, p)
        c.drawCircle(r.left + w * 0.84f, r.top + h * 0.78f, h * 0.07f, p)
    }

    fun visualiser() = IconBanner("Visualiser", 0xFF00BFA5.toInt(), 0xFF304FFE.toInt()) { c, r, p ->
        val heights = floatArrayOf(0.45f, 0.75f, 1.0f, 0.6f, 0.85f, 0.4f, 0.7f)
        val colours = intArrayOf(
            0xFFFFFFFF.toInt(), 0xFFE0F7FA.toInt(), 0xFFB2EBF2.toInt(), 0xFFFFFFFF.toInt(),
            0xFFE0F7FA.toInt(), 0xFFB2EBF2.toInt(), 0xFFFFFFFF.toInt()
        )
        val n = heights.size
        val slot = r.width() / n
        val barW = slot * 0.7f
        p.style = Paint.Style.FILL
        for (i in 0 until n) {
            val x = r.left + i * slot + (slot - barW) / 2f
            val top = r.bottom - r.height() * heights[i]
            p.color = colours[i]
            c.drawRoundRect(RectF(x, top, x + barW, r.bottom), barW * 0.25f, barW * 0.25f, p)
        }
    }

    fun windowSwap() = IconBanner("WindowSwap", 0xFF29B6F6.toInt(), 0xFF2E7D32.toInt()) { c, r, p ->
        val w = r.width()
        val frame = RectF(r.left + w * 0.06f, r.top, r.right - w * 0.06f, r.bottom)
        // View through the window: sky, sun, hills
        c.save()
        c.clipRect(frame)
        p.color = 0xFF81D4FA.toInt()
        c.drawRect(frame, p)
        p.color = 0xFFFFEE58.toInt()
        c.drawCircle(frame.left + frame.width() * 0.72f, frame.top + frame.height() * 0.30f, frame.height() * 0.14f, p)
        p.color = 0xFF66BB6A.toInt()
        c.drawCircle(frame.left + frame.width() * 0.25f, frame.bottom + frame.height() * 0.25f, frame.height() * 0.55f, p)
        p.color = 0xFF388E3C.toInt()
        c.drawCircle(frame.left + frame.width() * 0.80f, frame.bottom + frame.height() * 0.35f, frame.height() * 0.6f, p)
        c.restore()
        // Window frame and bars
        p.color = Color.WHITE
        p.style = Paint.Style.STROKE
        p.strokeWidth = w * 0.06f
        c.drawRect(frame, p)
        p.strokeWidth = w * 0.035f
        c.drawLine(frame.centerX(), frame.top, frame.centerX(), frame.bottom, p)
        c.drawLine(frame.left, frame.centerY(), frame.right, frame.centerY(), p)
    }

    fun magazines() = IconBanner("Magazines", 0xFFFFB300.toInt(), 0xFFE65100.toInt()) { c, r, p ->
        val w = r.width()
        val h = r.height()
        // Back magazine, tilted
        c.save()
        c.rotate(-10f, r.centerX(), r.centerY())
        p.color = 0xFFFFE0B2.toInt()
        c.drawRect(r.left + w * 0.14f, r.top + h * 0.02f, r.left + w * 0.80f, r.bottom - h * 0.02f, p)
        c.restore()
        // Front magazine
        val front = RectF(r.left + w * 0.26f, r.top + h * 0.04f, r.right - w * 0.10f, r.bottom)
        p.color = Color.WHITE
        c.drawRect(front, p)
        // Masthead
        p.color = 0xFFD84315.toInt()
        c.drawRect(front.left, front.top, front.right, front.top + front.height() * 0.2f, p)
        // Cover picture
        p.color = 0xFF4FC3F7.toInt()
        c.drawRect(front.left + front.width() * 0.1f, front.top + front.height() * 0.28f, front.right - front.width() * 0.1f, front.top + front.height() * 0.64f, p)
        // Text lines
        p.color = 0xFF9E9E9E.toInt()
        for (i in 0 until 3) {
            val y = front.top + front.height() * (0.72f + i * 0.09f)
            c.drawRect(front.left + front.width() * 0.1f, y, front.right - front.width() * (0.1f + i * 0.12f), y + front.height() * 0.04f, p)
        }
    }

    fun retroGames() = IconBanner("Retro Games", 0xFF7C4DFF.toInt(), 0xFFC51162.toInt()) { c, r, p ->
        drawCassette(c, r, p)
    }

    fun search(title: String) = IconBanner(title, 0xFF8D6E63.toInt(), 0xFF4E342E.toInt()) { c, r, p ->
        val w = r.width()
        p.color = Color.WHITE
        p.style = Paint.Style.STROKE
        p.strokeWidth = w * 0.10f
        p.strokeCap = Paint.Cap.ROUND
        c.drawCircle(r.left + w * 0.42f, r.top + w * 0.42f, w * 0.26f, p)
        c.drawLine(r.left + w * 0.62f, r.top + w * 0.62f, r.left + w * 0.88f, r.top + w * 0.88f, p)
    }

    fun help() = IconBanner("Setup & tips", 0xFF546E7A.toInt(), 0xFF263238.toInt()) { c, r, p ->
        p.color = Color.WHITE
        c.drawCircle(r.centerX(), r.centerY(), r.width() * 0.46f, p)
        p.color = 0xFF37474F.toInt()
        p.textAlign = Paint.Align.CENTER
        p.typeface = Typeface.DEFAULT_BOLD
        p.textSize = r.height() * 0.62f
        c.drawText("?", r.centerX(), r.centerY() + r.height() * 0.22f, p)
    }

    /** ZX Spectrum: black with the famous rainbow stripes. */
    fun spectrum() = IconBanner("ZX Spectrum 128K", 0xFF212121.toInt(), 0xFF000000.toInt()) { c, r, p ->
        val stripes = intArrayOf(0xFFE53935.toInt(), 0xFFFDD835.toInt(), 0xFF43A047.toInt(), 0xFF00ACC1.toInt())
        val w = r.width()
        val stripeW = w * 0.13f
        for (i in stripes.indices) {
            val path = Path()
            val x = r.left + w * 0.12f + i * stripeW
            path.moveTo(x, r.bottom)
            path.lineTo(x + stripeW, r.bottom)
            path.lineTo(x + stripeW + r.height(), r.top)
            path.lineTo(x + r.height(), r.top)
            path.close()
            p.color = stripes[i]
            c.drawPath(path, p)
        }
    }

    /** Commodore 16 / Plus/4: charcoal case with a row of keys. */
    fun c16() = IconBanner("Commodore 16 / Plus/4", 0xFF455A64.toInt(), 0xFF1C2529.toInt()) { c, r, p ->
        val w = r.width()
        val h = r.height()
        val body = RectF(r.left - w * 0.15f, r.top + h * 0.25f, r.right + w * 0.15f, r.bottom - h * 0.05f)
        p.color = 0xFF263238.toInt()
        c.drawRoundRect(body, h * 0.08f, h * 0.08f, p)
        val keyW = body.width() / 10f
        for (row in 0 until 3) {
            for (k in 0 until 9) {
                val x = body.left + keyW * 0.5f + k * keyW + row * keyW * 0.2f
                val y = body.top + h * 0.08f + row * h * 0.2f
                p.color = if (row == 0 && k > 6) 0xFFFFA726.toInt() else 0xFFB0BEC5.toInt()
                c.drawRoundRect(RectF(x, y, x + keyW * 0.8f, y + h * 0.15f), keyW * 0.1f, keyW * 0.1f, p)
            }
        }
    }

    /** Sega Mega Drive: black and red, with its joypad. */
    fun megaDrive() = IconBanner("Mega Drive", 0xFF2B2B2B.toInt(), 0xFF8E0000.toInt()) { c, r, _ ->
        val wide = RectF(r.centerX() - r.width() * 0.95f, r.top + r.height() * 0.10f, r.centerX() + r.width() * 0.95f, r.bottom)
        MachineArt.megaDrivePad(c, wide)
    }

    /** SNES: grey and purple, with the PAL joypad. */
    fun snes() = IconBanner("SNES", 0xFF9E9EAA.toInt(), 0xFF4A3B78.toInt()) { c, r, _ ->
        val wide = RectF(r.centerX() - r.width() * 0.95f, r.top + r.height() * 0.15f, r.centerX() + r.width() * 0.95f, r.bottom - r.height() * 0.05f)
        MachineArt.snesPad(c, wide)
    }

    /** SEALOOK for Cats: under the sea, with fish for the cats to watch. */
    fun sealook() = IconBanner("SEALOOK", 0xFF4FC3F7.toInt(), 0xFF01579B.toInt()) { c, r, p ->
        val w = r.width()
        val h = r.height()
        p.style = Paint.Style.FILL
        // Light rays from the surface
        p.color = 0x22FFFFFF
        for (i in 0 until 3) {
            val x = r.left + w * (0.15f + i * 0.3f)
            val ray = Path()
            ray.moveTo(x, r.top - h * 0.1f)
            ray.lineTo(x + w * 0.10f, r.top - h * 0.1f)
            ray.lineTo(x + w * 0.22f, r.bottom)
            ray.lineTo(x + w * 0.02f, r.bottom)
            ray.close()
            c.drawPath(ray, p)
        }
        // Fish: body, tail and eye
        fun fish(cx: Float, cy: Float, size: Float, colour: Int, facingLeft: Boolean) {
            val dir = if (facingLeft) -1f else 1f
            p.color = colour
            c.drawOval(RectF(cx - size, cy - size * 0.55f, cx + size, cy + size * 0.55f), p)
            val tail = Path()
            tail.moveTo(cx - dir * size * 0.8f, cy)
            tail.lineTo(cx - dir * size * 1.6f, cy - size * 0.6f)
            tail.lineTo(cx - dir * size * 1.6f, cy + size * 0.6f)
            tail.close()
            c.drawPath(tail, p)
            p.color = 0xFFFFFFFF.toInt()
            c.drawCircle(cx + dir * size * 0.5f, cy - size * 0.12f, size * 0.17f, p)
            p.color = 0xFF000000.toInt()
            c.drawCircle(cx + dir * size * 0.55f, cy - size * 0.12f, size * 0.08f, p)
        }
        fish(r.left + w * 0.30f, r.top + h * 0.35f, h * 0.16f, 0xFFFF7043.toInt(), false)
        fish(r.left + w * 0.72f, r.top + h * 0.62f, h * 0.20f, 0xFFFFD54F.toInt(), true)
        fish(r.left + w * 0.55f, r.top + h * 0.20f, h * 0.10f, 0xFF80DEEA.toInt(), true)
        // Bubbles
        p.style = Paint.Style.STROKE
        p.strokeWidth = h * 0.025f
        p.color = 0xAAFFFFFF.toInt()
        c.drawCircle(r.left + w * 0.86f, r.top + h * 0.30f, h * 0.05f, p)
        c.drawCircle(r.left + w * 0.90f, r.top + h * 0.15f, h * 0.035f, p)
        c.drawCircle(r.left + w * 0.12f, r.top + h * 0.70f, h * 0.04f, p)
        p.style = Paint.Style.FILL
        // Seabed and weed
        p.color = 0xFF2E7D32.toInt()
        for (i in 0 until 4) {
            val x = r.left + w * (0.08f + i * 0.27f)
            c.drawRoundRect(RectF(x, r.bottom - h * (0.25f + (i % 2) * 0.12f), x + w * 0.035f, r.bottom), w * 0.02f, w * 0.02f, p)
        }
        p.color = 0xFFD7B98E.toInt()
        c.drawRect(r.left - w * 0.1f, r.bottom - h * 0.06f, r.right + w * 0.1f, r.bottom + h * 0.1f, p)
    }

    /** HDMI input: dark slate with an HDMI plug and cable. */
    fun hdmi() = IconBanner("HDMI", 0xFF455A64.toInt(), 0xFF102027.toInt()) { c, r, p ->
        val w = r.width()
        val h = r.height()
        p.style = Paint.Style.FILL
        // Cable coming in from the left
        p.color = 0xFF212121.toInt()
        c.drawRoundRect(RectF(r.left - w * 0.30f, r.centerY() - h * 0.09f, r.left + w * 0.30f, r.centerY() + h * 0.09f), h * 0.09f, h * 0.09f, p)
        // Moulded plug body
        p.color = 0xFF263238.toInt()
        c.drawRoundRect(RectF(r.left + w * 0.18f, r.centerY() - h * 0.24f, r.left + w * 0.58f, r.centerY() + h * 0.24f), h * 0.08f, h * 0.08f, p)
        // Metal connector: the HDMI shape, wide at the top with angled lower corners
        val metal = android.graphics.Path()
        val left = r.left + w * 0.56f
        val right = r.right - w * 0.04f
        val top = r.centerY() - h * 0.17f
        val bottom = r.centerY() + h * 0.17f
        metal.moveTo(left, top)
        metal.lineTo(right, top)
        metal.lineTo(right, bottom - h * 0.10f)
        metal.lineTo(right - w * 0.06f, bottom)
        metal.lineTo(left, bottom)
        metal.close()
        p.color = 0xFFCFD8DC.toInt()
        c.drawPath(metal, p)
        // The dark slot inside with gold contacts
        p.color = 0xFF37474F.toInt()
        c.drawRect(left + w * 0.04f, top + h * 0.08f, right - w * 0.05f, bottom - h * 0.12f, p)
        p.color = 0xFFFFC107.toInt()
        var x = left + w * 0.06f
        while (x < right - w * 0.08f) {
            c.drawRect(x, top + h * 0.10f, x + w * 0.012f, top + h * 0.17f, p)
            x += w * 0.03f
        }
    }

    /** Arcade: neon purple with a joystick and fire buttons. */
    fun arcade() = IconBanner("Arcade", 0xFFAD1457.toInt(), 0xFF311B92.toInt()) { c, r, p ->
        drawJoystick(c, RectF(r.left - r.width() * 0.10f, r.top + r.height() * 0.05f, r.right + r.width() * 0.10f, r.bottom), p)
    }

    /** An arcade control panel: ball-top joystick and three fire buttons. */
    fun drawJoystick(c: Canvas, r: RectF, p: Paint) {
        val w = r.width()
        val h = r.height()
        p.style = Paint.Style.FILL
        // Panel
        p.color = 0xFF1A1A1A.toInt()
        c.drawRoundRect(RectF(r.left, r.top + h * 0.55f, r.right, r.bottom), h * 0.08f, h * 0.08f, p)
        // Stick
        val sx = r.left + w * 0.27f
        p.color = 0xFF9E9E9E.toInt()
        c.drawRect(sx - w * 0.025f, r.top + h * 0.22f, sx + w * 0.025f, r.top + h * 0.72f, p)
        p.color = 0xFF000000.toInt()
        c.drawOval(RectF(sx - w * 0.10f, r.top + h * 0.64f, sx + w * 0.10f, r.top + h * 0.80f), p)
        p.color = 0xFFE53935.toInt()
        c.drawCircle(sx, r.top + h * 0.20f, h * 0.18f, p)
        p.color = 0x66FFFFFF
        c.drawCircle(sx - h * 0.06f, r.top + h * 0.14f, h * 0.05f, p)
        // Fire buttons
        val colours = intArrayOf(0xFFFFC107.toInt(), 0xFF29B6F6.toInt(), 0xFF66BB6A.toInt())
        for (i in colours.indices) {
            val bx = r.left + w * (0.56f + i * 0.14f)
            val by = r.top + h * (0.74f - (if (i == 1) 0.05f else 0f))
            p.color = 0xFF000000.toInt()
            c.drawCircle(bx, by + h * 0.02f, h * 0.085f, p)
            p.color = colours[i]
            c.drawCircle(bx, by, h * 0.075f, p)
        }
    }

    /** A cassette tape, used for the Retro Games tile. */
    fun drawCassette(c: Canvas, r: RectF, p: Paint) {
        val w = r.width()
        val h = r.height()
        val body = RectF(r.left - w * 0.12f, r.top + h * 0.12f, r.right + w * 0.12f, r.bottom - h * 0.06f)
        p.style = Paint.Style.FILL
        p.color = 0xFF212121.toInt()
        c.drawRoundRect(body, h * 0.08f, h * 0.08f, p)
        // Label
        p.color = 0xFFFFF8E1.toInt()
        val label = RectF(body.left + body.width() * 0.07f, body.top + body.height() * 0.08f, body.right - body.width() * 0.07f, body.top + body.height() * 0.66f)
        c.drawRoundRect(label, h * 0.04f, h * 0.04f, p)
        // Rainbow stripe across the label
        val stripeColours = intArrayOf(0xFFE53935.toInt(), 0xFFFDD835.toInt(), 0xFF43A047.toInt(), 0xFF00ACC1.toInt())
        val stripeH = label.height() * 0.07f
        for (i in stripeColours.indices) {
            p.color = stripeColours[i]
            val y = label.top + label.height() * 0.12f + i * stripeH
            c.drawRect(label.left, y, label.right, y + stripeH, p)
        }
        // Window with two reels
        p.color = 0xFF424242.toInt()
        val window = RectF(label.left + label.width() * 0.22f, label.top + label.height() * 0.50f, label.right - label.width() * 0.22f, label.bottom - label.height() * 0.08f)
        c.drawRoundRect(window, h * 0.05f, h * 0.05f, p)
        p.color = Color.WHITE
        val reelR = window.height() * 0.32f
        c.drawCircle(window.left + window.width() * 0.22f, window.centerY(), reelR, p)
        c.drawCircle(window.right - window.width() * 0.22f, window.centerY(), reelR, p)
        p.color = 0xFF424242.toInt()
        c.drawCircle(window.left + window.width() * 0.22f, window.centerY(), reelR * 0.45f, p)
        c.drawCircle(window.right - window.width() * 0.22f, window.centerY(), reelR * 0.45f, p)
        // Bottom tab
        p.color = 0xFF424242.toInt()
        val path = Path()
        path.moveTo(body.left + body.width() * 0.2f, body.bottom)
        path.lineTo(body.left + body.width() * 0.26f, body.bottom - body.height() * 0.2f)
        path.lineTo(body.right - body.width() * 0.26f, body.bottom - body.height() * 0.2f)
        path.lineTo(body.right - body.width() * 0.2f, body.bottom)
        path.close()
        c.drawPath(path, p)
    }
}
