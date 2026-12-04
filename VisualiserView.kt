package com.projectorhome.launcher

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextClock
import android.widget.TextView
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/** Full-screen visuals: Ident, Graphic EQ, Waveform and Tunnel. */
class VisualiserView(context: Context, private val audio: AudioLevels) : FrameLayout(context) {

    var mode = 0
        private set

    private val canvasView = VisCanvas(context, audio)
    private var glView: GLSurfaceView? = null
    private val identLayer = LinearLayout(context)
    private val logoView = ImageView(context)
    private val identName = label(46f)
    private val cornerName = label(26f)
    private val ticker = label(26f)
    private val modeLabel = label(30f)
    private val hint = label(18f)
    private val hideMode = Runnable { modeLabel.animate().alpha(0f).setDuration(600).start() }
    private val hideHint = Runnable { hint.animate().alpha(0f).setDuration(600).start() }

    init {
        setBackgroundColor(Color.BLACK)
        addView(canvasView, LayoutParams(MATCH, MATCH))

        identLayer.orientation = LinearLayout.VERTICAL
        identLayer.gravity = Gravity.CENTER
        logoView.scaleType = ImageView.ScaleType.FIT_CENTER
        logoView.visibility = GONE
        identLayer.addView(logoView, LinearLayout.LayoutParams(d(300), d(300)))
        identName.gravity = Gravity.CENTER
        identName.maxLines = 2
        identName.setPadding(d(40), d(16), d(40), 0)
        identLayer.addView(identName, LinearLayout.LayoutParams(MATCH, WRAP))
        val identParams = LayoutParams(MATCH, MATCH)
        identParams.bottomMargin = d(60)
        addView(identLayer, identParams)

        cornerName.visibility = GONE
        val cornerParams = LayoutParams(WRAP, WRAP, Gravity.TOP or Gravity.START)
        cornerParams.setMargins(d(40), d(28), 0, 0)
        addView(cornerName, cornerParams)

        val clock = TextClock(context)
        clock.format12Hour = "h:mm"
        clock.format24Hour = "HH:mm"
        clock.textSize = 34f
        clock.setTextColor(Color.WHITE)
        clock.setShadowLayer(8f, 0f, 2f, Color.BLACK)
        val clockParams = LayoutParams(WRAP, WRAP, Gravity.TOP or Gravity.END)
        clockParams.setMargins(0, d(24), d(40), 0)
        addView(clock, clockParams)

        ticker.setSingleLine()
        ticker.ellipsize = TextUtils.TruncateAt.MARQUEE
        ticker.marqueeRepeatLimit = -1
        ticker.setHorizontallyScrolling(true)
        ticker.setBackgroundColor(0x99000000.toInt())
        ticker.setPadding(d(40), d(12), d(40), d(12))
        addView(ticker, LayoutParams(MATCH, WRAP, Gravity.BOTTOM))
        ticker.isSelected = true

        modeLabel.alpha = 0f
        val modeParams = LayoutParams(WRAP, WRAP, Gravity.TOP or Gravity.CENTER_HORIZONTAL)
        modeParams.setMargins(0, d(28), 0, 0)
        addView(modeLabel, modeParams)

        hint.alpha = 0f
        hint.gravity = Gravity.CENTER
        hint.setBackgroundColor(0x99000000.toInt())
        hint.setPadding(d(20), d(8), d(20), d(8))
        val hintParams = LayoutParams(WRAP, WRAP, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL)
        hintParams.setMargins(d(40), 0, d(40), d(90))
        addView(hint, hintParams)
    }

    private fun d(v: Int): Int = context.dp(v)

    private fun label(size: Float): TextView {
        val tv = TextView(context)
        tv.textSize = size
        tv.setTextColor(Color.WHITE)
        tv.setShadowLayer(8f, 0f, 2f, Color.BLACK)
        return tv
    }

    fun setMode(m: Int) {
        mode = ((m % MODES) + MODES) % MODES
        identLayer.visibility = if (mode == 0) VISIBLE else GONE
        cornerName.visibility = if (mode == 0) GONE else VISIBLE
        canvasView.mode = mode
        if (mode == 3) {
            if (glView == null) {
                val gl = GLSurfaceView(context)
                gl.setEGLContextClientVersion(2)
                gl.setRenderer(TunnelRenderer(audio))
                // Draw at half resolution and scale up, so slower projectors stay smooth.
                val dm = resources.displayMetrics
                gl.holder.setFixedSize(max(320, dm.widthPixels / 2), max(180, dm.heightPixels / 2))
                addView(gl, 0, LayoutParams(MATCH, MATCH))
                glView = gl
            }
            canvasView.visibility = GONE
        } else {
            val gl = glView
            if (gl != null) {
                gl.onPause()
                removeView(gl)
            }
            glView = null
            canvasView.visibility = VISIBLE
            canvasView.invalidate()
        }
        modeLabel.text = MODE_NAMES[mode]
        modeLabel.animate().cancel()
        modeLabel.alpha = 1f
        removeCallbacks(hideMode)
        postDelayed(hideMode, 1500)
    }

    fun setStationName(name: String) {
        identName.text = name
        cornerName.text = name
    }

    fun setLogo(bitmap: Bitmap?) {
        logoView.setImageBitmap(bitmap)
        logoView.visibility = if (bitmap == null) GONE else VISIBLE
    }

    fun setTicker(text: String) {
        // Short text is repeated so it always scrolls like a news ticker.
        val padded = if (text.length < 70) "$text       •       $text       •       $text" else text
        if (ticker.text.toString() != padded) {
            ticker.text = padded
            ticker.isSelected = true
        }
    }

    fun showHint(text: String, millis: Long) {
        hint.text = text
        hint.animate().cancel()
        hint.alpha = 1f
        removeCallbacks(hideHint)
        postDelayed(hideHint, millis)
    }

    fun onResume() {
        glView?.onResume()
    }

    fun onPause() {
        glView?.onPause()
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        removeCallbacks(hideMode)
        removeCallbacks(hideHint)
    }

    companion object {
        const val MODES = 4
        val MODE_NAMES = listOf("Ident", "Graphic EQ", "Waveform", "Tunnel")
    }
}

/** Draws the Ident background, Graphic EQ and Waveform modes. */
private class VisCanvas(context: Context, private val audio: AudioLevels) : View(context) {

    var mode = 0
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val hsv = FloatArray(3)
    private val start = System.currentTimeMillis()

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        audio.tick()
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val t = (System.currentTimeMillis() - start) / 1000f
        when (mode) {
            0 -> drawIdent(canvas, w, h, t)
            1 -> drawEq(canvas, w, h, t)
            2 -> drawWave(canvas, w, h, t)
        }
        if (visibility == VISIBLE) postInvalidateOnAnimation()
    }

    private fun drawIdent(c: Canvas, w: Float, h: Float, t: Float) {
        hsv[0] = (t * 6f) % 360f
        hsv[1] = 0.6f
        hsv[2] = 0.28f
        val a = Color.HSVToColor(hsv)
        hsv[0] = (t * 6f + 120f) % 360f
        hsv[2] = 0.08f
        val b = Color.HSVToColor(hsv)
        paint.style = Paint.Style.FILL
        paint.shader = LinearGradient(0f, 0f, w, h, a, b, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w, h, paint)
        // A soft glow behind the logo that pulses with the bass.
        val cy = h * 0.44f
        val r = h * (0.30f + audio.bass * 0.14f)
        paint.shader = RadialGradient(w / 2f, cy, r, 0x55FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP)
        c.drawCircle(w / 2f, cy, r, paint)
        paint.shader = null
    }

    private fun drawEq(c: Canvas, w: Float, h: Float, t: Float) {
        c.drawColor(Color.BLACK)
        val n = AudioLevels.BANDS
        val left = w * 0.06f
        val right = w * 0.94f
        val bottom = h * 0.78f
        val maxH = h * 0.60f
        val slot = (right - left) / n
        val barW = slot * 0.72f
        val seg = h * 0.018f
        val gap = h * 0.006f
        paint.style = Paint.Style.FILL
        for (i in 0 until n) {
            val x = left + i * slot + (slot - barW) / 2f
            val barH = max(audio.bands[i] * maxH, h * 0.006f)
            hsv[0] = (200f - i * 200f / n + t * 10f) % 360f
            hsv[1] = 0.85f
            hsv[2] = 1f
            paint.color = Color.HSVToColor(hsv)
            var y = bottom
            while (y > bottom - barH) {
                c.drawRect(x, y - seg, x + barW, y, paint)
                y -= seg + gap
            }
            // Faint reflection under the bars.
            paint.alpha = 45
            c.drawRect(x, bottom + gap, x + barW, bottom + gap + barH * 0.25f, paint)
            // Peak dot that falls slowly.
            paint.color = Color.WHITE
            val py = bottom - audio.peaks[i] * maxH - seg
            c.drawRect(x, py - h * 0.008f, x + barW, py, paint)
        }
    }

    private fun drawWave(c: Canvas, w: Float, h: Float, t: Float) {
        c.drawColor(Color.BLACK)
        val cx = w / 2f
        val cy = h / 2f
        hsv[0] = (t * 20f) % 360f
        hsv[1] = 0.7f
        hsv[2] = 1f
        val colour = Color.HSVToColor(hsv)

        // Pulsing ring with the spectrum radiating out of it.
        paint.style = Paint.Style.STROKE
        val ringR = h * (0.20f + audio.bass * 0.16f)
        paint.color = colour
        paint.alpha = 110
        paint.strokeWidth = h * 0.006f + audio.mid * h * 0.02f
        c.drawCircle(cx, cy, ringR, paint)
        val n = AudioLevels.BANDS
        paint.alpha = 190
        paint.strokeWidth = h * 0.008f
        for (i in 0 until n * 2) {
            val level = audio.bands[if (i < n) i else 2 * n - 1 - i]
            val angle = i.toFloat() / (2 * n) * 2f * PI.toFloat() + t * 0.2f
            val r1 = ringR + h * 0.02f
            val r2 = r1 + level * h * 0.18f
            c.drawLine(cx + cos(angle) * r1, cy + sin(angle) * r1, cx + cos(angle) * r2, cy + sin(angle) * r2, paint)
        }

        // Oscilloscope line across the middle.
        val wave = audio.wave
        path.reset()
        if (wave.size > 1) {
            val count = wave.size
            for (i in 0 until count) {
                val x = w * i / (count - 1)
                val v = ((wave[i].toInt() and 0xFF) - 128) / 128f
                val y = cy + v * h * 0.3f
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
        } else {
            path.moveTo(0f, cy)
            path.lineTo(w, cy)
        }
        paint.color = Color.WHITE
        paint.alpha = 60
        paint.strokeWidth = h * 0.014f
        c.drawPath(path, paint)
        paint.color = colour
        paint.strokeWidth = h * 0.004f
        c.drawPath(path, paint)
        paint.style = Paint.Style.FILL
    }
}

/** An original audio-reactive rocky tunnel, drawn on the graphics chip. */
private class TunnelRenderer(private val audio: AudioLevels) : GLSurfaceView.Renderer {

    private var program = 0
    private var aPos = 0
    private var uRes = 0
    private var uTime = 0
    private var uDepth = 0
    private var uBass = 0
    private var uMid = 0
    private var uTreble = 0
    private var width = 1
    private var height = 1
    private var depth = 0f
    private val start = System.nanoTime()
    private var last = start

    private val quad: FloatBuffer = ByteBuffer.allocateDirect(8 * 4)
        .order(ByteOrder.nativeOrder())
        .asFloatBuffer()

    init {
        quad.put(floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f))
        quad.position(0)
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        program = link(compile(GLES20.GL_VERTEX_SHADER, VERTEX), compile(GLES20.GL_FRAGMENT_SHADER, FRAGMENT))
        aPos = GLES20.glGetAttribLocation(program, "aPos")
        uRes = GLES20.glGetUniformLocation(program, "uRes")
        uTime = GLES20.glGetUniformLocation(program, "uTime")
        uDepth = GLES20.glGetUniformLocation(program, "uDepth")
        uBass = GLES20.glGetUniformLocation(program, "uBass")
        uMid = GLES20.glGetUniformLocation(program, "uMid")
        uTreble = GLES20.glGetUniformLocation(program, "uTreble")
        last = System.nanoTime()
    }

    override fun onSurfaceChanged(gl: GL10?, w: Int, h: Int) {
        width = w
        height = h
        GLES20.glViewport(0, 0, w, h)
    }

    override fun onDrawFrame(gl: GL10?) {
        audio.tick()
        val now = System.nanoTime()
        val dt = ((now - last) / 1e9).toFloat().coerceIn(0f, 0.1f)
        last = now
        val t = (((now - start) / 1e9) % 3600.0).toFloat()
        // Fly faster when the bass hits. Wraps at 2000*pi so every pattern lines up.
        depth = (depth + dt * (1.0f + audio.bass * 5f + audio.mid * 1.5f)) % 6283.185f

        GLES20.glClearColor(0f, 0f, 0f, 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
        GLES20.glUseProgram(program)
        GLES20.glUniform2f(uRes, width.toFloat(), height.toFloat())
        GLES20.glUniform1f(uTime, t)
        GLES20.glUniform1f(uDepth, depth)
        GLES20.glUniform1f(uBass, audio.bass)
        GLES20.glUniform1f(uMid, audio.mid)
        GLES20.glUniform1f(uTreble, audio.treble)
        GLES20.glEnableVertexAttribArray(aPos)
        GLES20.glVertexAttribPointer(aPos, 2, GLES20.GL_FLOAT, false, 0, quad)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
    }

    private fun compile(type: Int, source: String): Int {
        val shader = GLES20.glCreateShader(type)
        GLES20.glShaderSource(shader, source)
        GLES20.glCompileShader(shader)
        return shader
    }

    private fun link(vertex: Int, fragment: Int): Int {
        val p = GLES20.glCreateProgram()
        GLES20.glAttachShader(p, vertex)
        GLES20.glAttachShader(p, fragment)
        GLES20.glLinkProgram(p)
        return p
    }

    companion object {
        private const val VERTEX = """
attribute vec2 aPos;
void main() {
  gl_Position = vec4(aPos, 0.0, 1.0);
}
"""

        private const val FRAGMENT = """
#ifdef GL_FRAGMENT_PRECISION_HIGH
precision highp float;
#else
precision mediump float;
#endif
uniform vec2 uRes;
uniform float uTime;
uniform float uDepth;
uniform float uBass;
uniform float uMid;
uniform float uTreble;

float hash(vec2 p) {
  return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453);
}

// Smooth noise that wraps around the tunnel wall without a seam.
float noise(vec2 p, float period) {
  vec2 i = floor(p);
  vec2 f = fract(p);
  f = f * f * (3.0 - 2.0 * f);
  float x0 = mod(i.x, period);
  float x1 = mod(i.x + 1.0, period);
  float a = hash(vec2(x0, i.y));
  float b = hash(vec2(x1, i.y));
  float c = hash(vec2(x0, i.y + 1.0));
  float d = hash(vec2(x1, i.y + 1.0));
  return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);
}

void main() {
  vec2 p = (gl_FragCoord.xy - 0.5 * uRes) / uRes.y;
  p -= 0.18 * vec2(sin(uTime * 0.37), cos(uTime * 0.29));
  float r = length(p);
  float a = atan(p.y, p.x) / 6.28318 + 0.5;
  float z = 0.35 / max(r, 0.001) + uDepth;
  float spin = a + uTime * 0.03 + 0.08 * sin(z * 0.5);

  vec2 uv = vec2(spin * 16.0, z * 2.0);
  float rock = noise(uv, 16.0) * 0.6 + noise(uv * 2.0, 32.0) * 0.3 + noise(uv * 4.0, 64.0) * 0.1;

  float rings = 0.5 + 0.5 * sin(z * 3.0);
  vec3 base = 0.55 + 0.45 * cos(vec3(0.0, 2.1, 4.2) + z * 0.3 + uTime * 0.12 + uMid * 2.0);
  vec3 col = base * (0.35 + 0.9 * rock) * (0.7 + 0.3 * rings);

  float seam = smoothstep(0.92, 1.0, rings) * (0.4 + 1.6 * uBass);
  col += vec3(1.0, 0.85, 0.6) * seam;

  col *= smoothstep(0.0, 0.5, r) * 1.2;
  col += vec3(0.9, 0.95, 1.0) * pow(max(0.0, 1.0 - r * 6.0), 2.0) * (0.5 + uTreble);
  gl_FragColor = vec4(col, 1.0);
}
"""
    }
}
