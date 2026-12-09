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
import android.graphics.drawable.Drawable

/**
 * Stylised drawings of the machines (no brand logos), used on the game-picker
 * backgrounds, the Retro Games screen and the tiles.
 */
object MachineArt {

    private fun paint() = Paint(Paint.ANTI_ALIAS_FLAG)

    /** The machine, with its joypad for the consoles, fitted into r. */
    fun scene(c: Canvas, system: RetroSystem, r: RectF) {
        when (system.id) {
            "spectrum" -> spectrum(c, r)
            "c16" -> c16(c, r)
            "megadrive" -> {
                megaDriveConsole(c, RectF(r.left, r.top, r.left + r.width() * 0.66f, r.bottom - r.height() * 0.08f))
                megaDrivePad(c, RectF(r.left + r.width() * 0.52f, r.top + r.height() * 0.48f, r.right, r.bottom))
            }
            "snes" -> {
                snesConsole(c, RectF(r.left, r.top, r.left + r.width() * 0.66f, r.bottom - r.height() * 0.08f))
                snesPad(c, RectF(r.left + r.width() * 0.50f, r.top + r.height() * 0.50f, r.right, r.bottom))
            }
            "arcade" -> {
                val cabW = minOf(r.height() * 0.46f, r.width() / 2.2f)
                cabinet(c, RectF(r.right - cabW * 2.15f, r.top + r.height() * 0.06f, r.right - cabW * 1.15f, r.bottom), 0xFF6A1B9A.toInt())
                cabinet(c, RectF(r.right - cabW * 1.05f, r.top, r.right - cabW * 0.05f, r.bottom), 0xFFC62828.toInt())
            }
        }
    }

    /** The ZX Spectrum 128K: black wedge, rubbery keys, heatsink and rainbow flash. */
    fun spectrum(c: Canvas, r: RectF) {
        val p = paint()
        val w = r.width()
        val h = r.height()
        val body = Path()
        body.moveTo(r.left + w * 0.04f, r.top + h * 0.22f)
        body.lineTo(r.right - w * 0.04f, r.top + h * 0.22f)
        body.lineTo(r.right, r.bottom)
        body.lineTo(r.left, r.bottom)
        body.close()
        p.shader = LinearGradient(0f, r.top, 0f, r.bottom, 0xFF2A2A2A.toInt(), 0xFF111111.toInt(), Shader.TileMode.CLAMP)
        c.drawPath(body, p)
        p.shader = null
        p.color = 0xFF444444.toInt()
        c.drawRect(r.left + w * 0.04f, r.top + h * 0.22f, r.right - w * 0.04f, r.top + h * 0.25f, p)
        // Heatsink on the right
        p.color = 0xFF5A5A5A.toInt()
        for (i in 0 until 7) {
            val x = r.right - w * 0.15f + i * w * 0.016f
            c.drawRect(x, r.top + h * 0.30f, x + w * 0.008f, r.top + h * 0.62f, p)
        }
        // Keyboard
        val rows = 5
        val cols = 12
        val left = r.left + w * 0.08f
        val right = r.right - w * 0.20f
        val top = r.top + h * 0.32f
        val bottom = r.bottom - h * 0.12f
        val kw = (right - left) / cols
        val kh = (bottom - top) / rows
        for (row in 0 until rows) {
            for (col in 0 until cols) {
                if (row == rows - 1 && col in 3..8 && col != 3) continue // space bar area
                val x = left + col * kw + row * kw * 0.12f
                val y = top + row * kh
                val keyW = if (row == rows - 1 && col == 3) kw * 6f else kw
                p.color = 0xFF262626.toInt()
                c.drawRoundRect(RectF(x + kw * 0.08f, y + kh * 0.1f, x + keyW - kw * 0.08f, y + kh * 0.9f), kw * 0.15f, kw * 0.15f, p)
                p.color = 0xFF4A4A4A.toInt()
                c.drawRect(x + kw * 0.15f, y + kh * 0.14f, x + keyW - kw * 0.15f, y + kh * 0.24f, p)
            }
        }
        // Rainbow flash in the corner
        val stripes = intArrayOf(0xFFE53935.toInt(), 0xFFFDD835.toInt(), 0xFF43A047.toInt(), 0xFF00ACC1.toInt())
        val sw = w * 0.018f
        for (i in stripes.indices) {
            val path = Path()
            val x = r.right - w * 0.17f + i * sw
            path.moveTo(x, r.bottom - h * 0.02f)
            path.lineTo(x + sw, r.bottom - h * 0.02f)
            path.lineTo(x + sw + h * 0.08f, r.bottom - h * 0.10f)
            path.lineTo(x + h * 0.08f, r.bottom - h * 0.10f)
            path.close()
            p.color = stripes[i]
            c.drawPath(path, p)
        }
    }

    /** The Commodore 16: charcoal case with light keys. */
    fun c16(c: Canvas, r: RectF) {
        val p = paint()
        val w = r.width()
        val h = r.height()
        val body = Path()
        body.moveTo(r.left + w * 0.03f, r.top + h * 0.20f)
        body.lineTo(r.right - w * 0.03f, r.top + h * 0.20f)
        body.lineTo(r.right, r.bottom)
        body.lineTo(r.left, r.bottom)
        body.close()
        p.shader = LinearGradient(0f, r.top, 0f, r.bottom, 0xFF3A3F44.toInt(), 0xFF1E2226.toInt(), Shader.TileMode.CLAMP)
        c.drawPath(body, p)
        p.shader = null
        p.color = 0xFF55606A.toInt()
        c.drawRect(r.left + w * 0.03f, r.top + h * 0.20f, r.right - w * 0.03f, r.top + h * 0.24f, p)
        val rows = 5
        val cols = 14
        val left = r.left + w * 0.07f
        val right = r.right - w * 0.07f
        val top = r.top + h * 0.32f
        val bottom = r.bottom - h * 0.10f
        val kw = (right - left) / cols
        val kh = (bottom - top) / rows
        for (row in 0 until rows) {
            for (col in 0 until cols) {
                if (row == rows - 1 && col in 4..10 && col != 4) continue
                val x = left + col * kw + row * kw * 0.1f
                val y = top + row * kh
                val keyW = if (row == rows - 1 && col == 4) kw * 7f else kw
                p.color = if (row == 0 && col >= cols - 4) 0xFFFFA726.toInt() else 0xFFB8BEC4.toInt()
                c.drawRoundRect(RectF(x + kw * 0.08f, y + kh * 0.1f, x + keyW - kw * 0.08f, y + kh * 0.9f), kw * 0.12f, kw * 0.12f, p)
            }
        }
    }

    /** An upright arcade cabinet, side-on slightly: marquee, screen, control panel, coin door. */
    fun cabinet(c: Canvas, r: RectF, colour: Int) {
        val p = paint()
        val w = r.width()
        val h = r.height()
        // Body
        val body = Path()
        body.moveTo(r.left + w * 0.05f, r.top)
        body.lineTo(r.right - w * 0.05f, r.top)
        body.lineTo(r.right - w * 0.05f, r.top + h * 0.50f)
        body.lineTo(r.right, r.top + h * 0.60f)
        body.lineTo(r.right - w * 0.05f, r.bottom)
        body.lineTo(r.left + w * 0.05f, r.bottom)
        body.lineTo(r.left, r.top + h * 0.60f)
        body.lineTo(r.left + w * 0.05f, r.top + h * 0.50f)
        body.close()
        p.shader = LinearGradient(r.left, 0f, r.right, 0f, colour, 0xFF120018.toInt(), Shader.TileMode.CLAMP)
        c.drawPath(body, p)
        p.shader = null
        // Marquee
        p.shader = LinearGradient(r.left, r.top, r.right, r.top, 0xFFFFEB3B.toInt(), 0xFFFF4081.toInt(), Shader.TileMode.CLAMP)
        c.drawRect(r.left + w * 0.10f, r.top + h * 0.03f, r.right - w * 0.10f, r.top + h * 0.12f, p)
        p.shader = null
        // Screen bezel and glowing screen
        p.color = 0xFF0A0A0A.toInt()
        c.drawRect(r.left + w * 0.10f, r.top + h * 0.15f, r.right - w * 0.10f, r.top + h * 0.48f, p)
        p.shader = LinearGradient(0f, r.top + h * 0.18f, 0f, r.top + h * 0.45f, 0xFF00E5FF.toInt(), 0xFF1A237E.toInt(), Shader.TileMode.CLAMP)
        c.drawRect(r.left + w * 0.16f, r.top + h * 0.18f, r.right - w * 0.16f, r.top + h * 0.45f, p)
        p.shader = null
        // Little invaders on the screen
        p.color = 0xFFFFFFFF.toInt()
        val px = w * 0.035f
        for (k in 0 until 3) {
            val x = r.left + w * (0.25f + k * 0.18f)
            val y = r.top + h * 0.24f
            c.drawRect(x, y, x + px * 3, y + px * 1.5f, p)
            c.drawRect(x - px * 0.5f, y + px * 1.5f, x + px * 3.5f, y + px * 2.5f, p)
        }
        p.color = 0xFF76FF03.toInt()
        c.drawRect(r.centerX() - px * 1.5f, r.top + h * 0.40f, r.centerX() + px * 1.5f, r.top + h * 0.43f, p)
        // Control panel with stick and buttons
        p.color = 0xFF212121.toInt()
        val panel = Path()
        panel.moveTo(r.left + w * 0.02f, r.top + h * 0.56f)
        panel.lineTo(r.right - w * 0.02f, r.top + h * 0.56f)
        panel.lineTo(r.right, r.top + h * 0.64f)
        panel.lineTo(r.left, r.top + h * 0.64f)
        panel.close()
        c.drawPath(panel, p)
        p.color = 0xFFE53935.toInt()
        c.drawCircle(r.left + w * 0.28f, r.top + h * 0.555f, w * 0.05f, p)
        p.color = 0xFFFFC107.toInt()
        c.drawCircle(r.left + w * 0.60f, r.top + h * 0.60f, w * 0.035f, p)
        p.color = 0xFF29B6F6.toInt()
        c.drawCircle(r.left + w * 0.74f, r.top + h * 0.60f, w * 0.035f, p)
        // Coin door
        p.color = 0xFF37474F.toInt()
        c.drawRect(r.left + w * 0.32f, r.top + h * 0.72f, r.right - w * 0.32f, r.top + h * 0.86f, p)
        p.color = 0xFFFF6F00.toInt()
        c.drawRect(r.left + w * 0.38f, r.top + h * 0.75f, r.left + w * 0.46f, r.top + h * 0.79f, p)
        c.drawRect(r.right - w * 0.46f, r.top + h * 0.75f, r.right - w * 0.38f, r.top + h * 0.79f, p)
    }

    /** The Mega Drive: black console with its round raised centre. */
    fun megaDriveConsole(c: Canvas, r: RectF) {
        val p = paint()
        val w = r.width()
        val h = r.height()
        val body = RectF(r.left, r.top + h * 0.22f, r.right, r.bottom)
        p.shader = LinearGradient(0f, body.top, 0f, body.bottom, 0xFF262626.toInt(), 0xFF0A0A0A.toInt(), Shader.TileMode.CLAMP)
        c.drawRoundRect(body, h * 0.10f, h * 0.10f, p)
        p.shader = null
        // Side ridges
        p.color = 0xFF2E2E2E.toInt()
        for (i in 0 until 4) {
            val y = body.top + body.height() * (0.25f + i * 0.15f)
            c.drawRect(body.right - w * 0.18f, y, body.right - w * 0.04f, y + body.height() * 0.05f, p)
        }
        // The round raised centre with rings
        val cx = body.left + body.width() * 0.42f
        val cy = body.centerY()
        val rad = body.height() * 0.44f
        p.color = 0xFF1C1C1C.toInt()
        c.drawCircle(cx, cy, rad, p)
        p.style = Paint.Style.STROKE
        p.strokeWidth = rad * 0.04f
        p.color = 0xFF3A3A3A.toInt()
        c.drawCircle(cx, cy, rad * 0.92f, p)
        c.drawCircle(cx, cy, rad * 0.70f, p)
        p.style = Paint.Style.FILL
        // Cartridge slot
        p.color = 0xFF000000.toInt()
        c.drawRoundRect(RectF(cx - rad * 0.55f, cy - rad * 0.12f, cx + rad * 0.55f, cy + rad * 0.12f), rad * 0.04f, rad * 0.04f, p)
        // Red accent and buttons
        p.color = 0xFFC62828.toInt()
        c.drawRect(body.left + w * 0.05f, body.bottom - body.height() * 0.16f, body.left + w * 0.14f, body.bottom - body.height() * 0.12f, p)
        p.color = 0xFF3A3A3A.toInt()
        c.drawRoundRect(RectF(body.left + w * 0.05f, body.top + body.height() * 0.2f, body.left + w * 0.13f, body.top + body.height() * 0.3f), 4f, 4f, p)
    }

    /** The Mega Drive's curved three-button joypad. */
    fun megaDrivePad(c: Canvas, r: RectF) {
        val p = paint()
        val w = r.width()
        val h = r.height()
        p.color = 0xFF1C1C1C.toInt()
        c.drawRoundRect(RectF(r.left + w * 0.10f, r.top + h * 0.15f, r.right - w * 0.10f, r.top + h * 0.72f), h * 0.32f, h * 0.32f, p)
        c.drawCircle(r.left + w * 0.24f, r.top + h * 0.60f, h * 0.36f, p)
        c.drawCircle(r.right - w * 0.24f, r.top + h * 0.60f, h * 0.36f, p)
        // D-pad
        val dx = r.left + w * 0.25f
        val dy = r.top + h * 0.48f
        val ds = h * 0.22f
        p.color = 0xFF2E2E2E.toInt()
        c.drawCircle(dx, dy, ds, p)
        p.color = 0xFF0E0E0E.toInt()
        c.drawRect(dx - ds * 0.75f, dy - ds * 0.25f, dx + ds * 0.75f, dy + ds * 0.25f, p)
        c.drawRect(dx - ds * 0.25f, dy - ds * 0.75f, dx + ds * 0.25f, dy + ds * 0.75f, p)
        // Three buttons in a slanted row
        p.color = 0xFF454545.toInt()
        for (i in 0 until 3) {
            c.drawCircle(r.left + w * (0.60f + i * 0.10f), r.top + h * (0.58f - i * 0.08f), h * 0.085f, p)
        }
        // Start
        p.color = 0xFF3A3A3A.toInt()
        c.drawRoundRect(RectF(r.left + w * 0.44f, r.top + h * 0.32f, r.left + w * 0.54f, r.top + h * 0.38f), h * 0.03f, h * 0.03f, p)
    }

    /** The PAL SNES: grey box with its sliders and cartridge slot. */
    fun snesConsole(c: Canvas, r: RectF) {
        val p = paint()
        val w = r.width()
        val h = r.height()
        val body = RectF(r.left, r.top + h * 0.25f, r.right, r.bottom)
        p.shader = LinearGradient(0f, body.top, 0f, body.bottom, 0xFFD8D8DC.toInt(), 0xFFA8A8B0.toInt(), Shader.TileMode.CLAMP)
        c.drawRoundRect(body, h * 0.12f, h * 0.12f, p)
        p.shader = null
        // Darker top panel
        p.color = 0xFF9C9CA6.toInt()
        c.drawRoundRect(RectF(body.left + w * 0.18f, body.top + body.height() * 0.08f, body.right - w * 0.18f, body.top + body.height() * 0.55f), h * 0.08f, h * 0.08f, p)
        // Cartridge slot
        p.color = 0xFF3A3A42.toInt()
        c.drawRoundRect(RectF(body.left + w * 0.30f, body.top + body.height() * 0.22f, body.right - w * 0.30f, body.top + body.height() * 0.32f), 6f, 6f, p)
        // Power and reset sliders
        p.color = 0xFF6E6A86.toInt()
        c.drawRoundRect(RectF(body.left + w * 0.06f, body.top + body.height() * 0.20f, body.left + w * 0.14f, body.top + body.height() * 0.34f), 6f, 6f, p)
        c.drawRoundRect(RectF(body.right - w * 0.14f, body.top + body.height() * 0.20f, body.right - w * 0.06f, body.top + body.height() * 0.34f), 6f, 6f, p)
        // Eject button
        p.color = 0xFF8A8A94.toInt()
        c.drawRoundRect(RectF(body.left + w * 0.42f, body.top + body.height() * 0.62f, body.right - w * 0.42f, body.top + body.height() * 0.72f), 6f, 6f, p)
        // Controller ports
        p.color = 0xFF55555E.toInt()
        c.drawRect(body.left + w * 0.30f, body.bottom - body.height() * 0.16f, body.left + w * 0.40f, body.bottom - body.height() * 0.06f, p)
        c.drawRect(body.right - w * 0.40f, body.bottom - body.height() * 0.16f, body.right - w * 0.30f, body.bottom - body.height() * 0.06f, p)
    }

    /** The PAL SNES joypad: grey, with the four coloured buttons. */
    fun snesPad(c: Canvas, r: RectF) {
        val p = paint()
        val w = r.width()
        val h = r.height()
        val cy = r.centerY()
        val rad = h * 0.42f
        p.color = 0xFFCFCFD4.toInt()
        c.drawRect(r.left + w * 0.25f, cy - rad * 0.8f, r.right - w * 0.25f, cy + rad * 0.8f, p)
        c.drawCircle(r.left + w * 0.25f, cy, rad, p)
        c.drawCircle(r.right - w * 0.25f, cy, rad, p)
        // D-pad
        val dx = r.left + w * 0.24f
        val ds = rad * 0.55f
        p.color = 0xFF2A2A2A.toInt()
        c.drawRect(dx - ds, cy - ds * 0.32f, dx + ds, cy + ds * 0.32f, p)
        c.drawRect(dx - ds * 0.32f, cy - ds, dx + ds * 0.32f, cy + ds, p)
        // Four coloured buttons in a diamond
        val bx = r.right - w * 0.25f
        val off = rad * 0.45f
        val br = rad * 0.22f
        p.color = 0xFF1E88E5.toInt()
        c.drawCircle(bx, cy - off, br, p)
        p.color = 0xFFE53935.toInt()
        c.drawCircle(bx + off, cy, br, p)
        p.color = 0xFFFDD835.toInt()
        c.drawCircle(bx, cy + off, br, p)
        p.color = 0xFF43A047.toInt()
        c.drawCircle(bx - off, cy, br, p)
        // Select and Start
        p.color = 0xFF6E6E76.toInt()
        c.drawRoundRect(RectF(r.centerX() - w * 0.09f, cy, r.centerX() - w * 0.02f, cy + rad * 0.18f), rad * 0.09f, rad * 0.09f, p)
        c.drawRoundRect(RectF(r.centerX() + w * 0.02f, cy, r.centerX() + w * 0.09f, cy + rad * 0.18f), rad * 0.09f, rad * 0.09f, p)
    }
}

/** The Retro Games screen background: all the machines along the bottom, softly dimmed. */
class MachineCollage : Drawable() {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun draw(canvas: Canvas) {
        val b = bounds
        val w = b.width().toFloat()
        val h = b.height().toFloat()
        if (w <= 0f || h <= 0f) return
        paint.shader = LinearGradient(0f, 0f, w, h, 0xFF311B92.toInt(), 0xFF0D0A1A.toInt(), Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, w, h, paint)
        paint.shader = null

        @Suppress("DEPRECATION")
        val layer = canvas.saveLayerAlpha(0f, h * 0.5f, w, h, 85, Canvas.ALL_SAVE_FLAG)
        val top = h * 0.68f
        val bottom = h * 0.98f
        MachineArt.spectrum(canvas, RectF(w * 0.01f, top, w * 0.19f, bottom))
        MachineArt.c16(canvas, RectF(w * 0.20f, top + h * 0.02f, w * 0.39f, bottom))
        MachineArt.scene(canvas, Retro.MEGADRIVE, RectF(w * 0.40f, top, w * 0.60f, bottom))
        MachineArt.scene(canvas, Retro.SNES, RectF(w * 0.61f, top, w * 0.80f, bottom))
        MachineArt.scene(canvas, Retro.ARCADE, RectF(w * 0.81f, h * 0.58f, w * 0.99f, bottom))
        canvas.restoreToCount(layer)

        // Fade the art into the background towards the top.
        paint.shader = LinearGradient(0f, h * 0.55f, 0f, h * 0.75f, 0xFF120E22.toInt(), 0x00120E22, Shader.TileMode.CLAMP)
        canvas.drawRect(0f, h * 0.55f, w, h * 0.75f, paint)
        paint.shader = null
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
