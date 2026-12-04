package com.projectorhome.launcher

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.Drawable

/** A simple tile picture: coloured gradient, a big emoji and a title. */
class BannerDrawable(
    private val emoji: String,
    private val title: String,
    private val colourTop: Int,
    private val colourBottom: Int
) : Drawable() {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun draw(canvas: Canvas) {
        val b = bounds
        val h = b.height().toFloat()
        if (h <= 0f) return
        paint.shader = LinearGradient(
            b.left.toFloat(), b.top.toFloat(), b.right.toFloat(), b.bottom.toFloat(),
            colourTop, colourBottom, Shader.TileMode.CLAMP
        )
        canvas.drawRoundRect(RectF(b), h * 0.06f, h * 0.06f, paint)
        paint.shader = null
        paint.color = Color.WHITE
        paint.textAlign = Paint.Align.CENTER
        paint.typeface = Typeface.DEFAULT
        paint.textSize = h * 0.40f
        canvas.drawText(emoji, b.exactCenterX(), b.top + h * 0.56f, paint)
        paint.typeface = Typeface.DEFAULT_BOLD
        paint.textSize = h * 0.15f
        canvas.drawText(title, b.exactCenterX(), b.top + h * 0.86f, paint)
    }

    override fun setAlpha(alpha: Int) {
        paint.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        paint.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}
