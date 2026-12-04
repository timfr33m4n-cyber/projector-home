package com.projectorhome.launcher

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.graphics.drawable.GradientDrawable
import android.media.ExifInterface
import android.os.Handler
import android.widget.ImageView
import java.io.File
import java.util.concurrent.ExecutorService

/** Cross-fades between two stacked ImageViews, loading pictures off the main thread. */
class Slideshow(
    private val viewA: ImageView,
    private val viewB: ImageView,
    private val executor: ExecutorService,
    private val handler: Handler,
    private val onPicturesFound: (Int) -> Unit,
    private val onShown: (File) -> Unit
) {
    private var files: List<File> = emptyList()
    private var index = 0
    private var failures = 0
    private var aIsFront = true
    private var intervalMs = 0L
    private var session = 0
    private val tick = Runnable { showNext() }

    fun start(dir: String, seconds: Int) {
        stop()
        val mySession = session
        intervalMs = seconds * 1000L
        executor.execute {
            val list = Media.filesIn(dir, Media.IMAGE_EXT).shuffled()
            handler.post {
                if (mySession != session) return@post
                files = list
                index = 0
                failures = 0
                onPicturesFound(list.size)
                if (list.isEmpty()) showDefault() else showNext()
            }
        }
    }

    fun stop() {
        session++
        handler.removeCallbacks(tick)
    }

    fun showDefault() {
        viewA.animate().cancel()
        viewB.animate().cancel()
        viewA.setImageDrawable(
            GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(0xFF0F2027.toInt(), 0xFF203A43.toInt(), 0xFF2C5364.toInt())
            )
        )
        viewA.alpha = 1f
        viewB.alpha = 0f
        viewB.setImageDrawable(null)
        aIsFront = true
    }

    private fun showNext() {
        if (files.isEmpty()) return
        val mySession = session
        val file = files[index % files.size]
        index++
        val metrics = viewA.resources.displayMetrics
        val w = if (viewA.width > 0) viewA.width else metrics.widthPixels
        val h = if (viewA.height > 0) viewA.height else metrics.heightPixels
        executor.execute {
            val bitmap = decode(file, w, h)
            handler.post {
                if (mySession != session) return@post
                if (bitmap != null) {
                    failures = 0
                    crossfade(bitmap)
                    onShown(file)
                    if (files.size > 1 && intervalMs > 0) handler.postDelayed(tick, intervalMs)
                } else {
                    failures++
                    if (failures < files.size) handler.post(tick)
                }
            }
        }
    }

    private fun crossfade(bitmap: Bitmap) {
        val front = if (aIsFront) viewA else viewB
        val back = if (aIsFront) viewB else viewA
        front.animate().cancel()
        back.animate().cancel()
        back.setImageBitmap(bitmap)
        back.alpha = 0f
        back.animate().alpha(1f).setDuration(1500).start()
        front.animate().alpha(0f).setDuration(1500).withEndAction { front.setImageDrawable(null) }.start()
        aIsFront = !aIsFront
    }

    private fun decode(file: File, reqW: Int, reqH: Int): Bitmap? = try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            null
        } else {
            var sample = 1
            while (bounds.outWidth / (sample * 2) >= reqW && bounds.outHeight / (sample * 2) >= reqH) {
                sample *= 2
            }
            val options = BitmapFactory.Options().apply { inSampleSize = sample }
            val bitmap = BitmapFactory.decodeFile(file.absolutePath, options)
            val rotation = exifRotation(file)
            if (bitmap != null && rotation != 0) {
                val matrix = Matrix().apply { postRotate(rotation.toFloat()) }
                Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
            } else {
                bitmap
            }
        }
    } catch (t: Throwable) {
        null
    }

    private fun exifRotation(file: File): Int = try {
        when (ExifInterface(file.absolutePath).getAttributeInt(
            ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL
        )) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90
            ExifInterface.ORIENTATION_ROTATE_180 -> 180
            ExifInterface.ORIENTATION_ROTATE_270 -> 270
            else -> 0
        }
    } catch (e: Exception) {
        0
    }
}
