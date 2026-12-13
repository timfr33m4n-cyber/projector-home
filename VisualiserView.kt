package com.projectorhome.launcher

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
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

/** Full-screen visuals: Ident, Graphic EQ, Waveform, Tunnel and Starfield. */
class VisualiserView(context: Context, private val audio: AudioLevels) : FrameLayout(context) {

    var mode = 0
        private set

    private val canvasView = VisCanvas(context, audio)
    private var glView: GLSurfaceView? = null
    private var glMode = -1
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
        if (mode >= 3) {
            if (glView != null && glMode != mode) {
                glView?.onPause()
                removeView(glView)
                glView = null
            }
            if (glView == null) {
                val gl = GLSurfaceView(context)
                gl.setEGLContextClientVersion(2)
                gl.setRenderer(if (mode == 4) StarfieldRenderer(audio) else TunnelRenderer(audio))
                glMode = mode
                // Draw at reduced resolution and scale up, so slower projectors stay smooth.
                val dm = resources.displayMetrics
                gl.holder.setFixedSize(max(320, dm.widthPixels * 2 / 5), max(180, dm.heightPixels * 2 / 5))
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
        const val MODES = 5
        val MODE_NAMES = listOf("Ident", "Graphic EQ", "Waveform", "Tunnel", "Starfield")
    }
}

/** Draws the Ident background, Graphic EQ and Waveform modes. */
private class VisCanvas(context: Context, private val audio: AudioLevels) : View(context) {

    var mode = 0
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val hsv = FloatArray(3)
    private val start = System.currentTimeMillis()
    private val spokes = FloatArray(AudioLevels.BANDS * 2 * 4)
    private val wavePoints = FloatArray((WAVE_POINTS - 1) * 4)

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
        paint.style = Paint.Style.STROKE

        // Pulsing ring.
        val ringR = h * (0.20f + audio.bass * 0.16f)
        paint.color = colour
        paint.alpha = 110
        paint.strokeWidth = h * 0.006f + audio.mid * h * 0.02f
        c.drawCircle(cx, cy, ringR, paint)

        // Spectrum spokes, drawn in one batch instead of 64 separate lines.
        val n = AudioLevels.BANDS
        val r1 = ringR + h * 0.02f
        for (i in 0 until n * 2) {
            val level = audio.bands[if (i < n) i else 2 * n - 1 - i]
            val angle = i.toFloat() / (2 * n) * 2f * PI.toFloat() + t * 0.2f
            val r2 = r1 + level * h * 0.18f
            val ca = cos(angle)
            val sa = sin(angle)
            val k = i * 4
            spokes[k] = cx + ca * r1
            spokes[k + 1] = cy + sa * r1
            spokes[k + 2] = cx + ca * r2
            spokes[k + 3] = cy + sa * r2
        }
        paint.alpha = 190
        paint.strokeWidth = h * 0.008f
        c.drawLines(spokes, paint)

        // Oscilloscope line: thinned to a fixed number of points, one batch, one pass.
        val wave = audio.wave
        val segments = WAVE_POINTS - 1
        var prevX = 0f
        var prevY = cy
        for (i in 0 until WAVE_POINTS) {
            val x = w * i / segments
            val y = if (wave.size > 1) {
                val sample = wave[i * (wave.size - 1) / segments].toInt() and 0xFF
                cy + (sample - 128) / 128f * h * 0.3f
            } else {
                cy
            }
            if (i > 0) {
                val k = (i - 1) * 4
                wavePoints[k] = prevX
                wavePoints[k + 1] = prevY
                wavePoints[k + 2] = x
                wavePoints[k + 3] = y
            }
            prevX = x
            prevY = y
        }
        paint.color = colour
        paint.strokeWidth = h * 0.005f
        c.drawLines(wavePoints, paint)
        paint.style = Paint.Style.FILL
    }

    companion object {
        private const val WAVE_POINTS = 256
    }
}

/**
 * An original audio-reactive rocky tunnel that bends and turns, with fog.
 * Drawn on the graphics chip.
 */
private class TunnelRenderer(private val audio: AudioLevels) : GLSurfaceView.Renderer {

    private var program = 0
    private var aPos = 0
    private var uRes = 0
    private var uTime = 0
    private var uDepth = 0
    private var uCam = 0
    private var uTan = 0
    private var uRoll = 0
    private var uBass = 0
    private var uMid = 0
    private var width = 1
    private var height = 1
    private var depth = 0.0
    private var roll = 0f
    private var bass = 0f
    private var mid = 0f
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
        uCam = GLES20.glGetUniformLocation(program, "uCam")
        uTan = GLES20.glGetUniformLocation(program, "uTan")
        uRoll = GLES20.glGetUniformLocation(program, "uRoll")
        uBass = GLES20.glGetUniformLocation(program, "uBass")
        uMid = GLES20.glGetUniformLocation(program, "uMid")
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

        // Ease the music in and out so nothing snaps or flashes.
        val ease = (dt * 2.5f).coerceAtMost(1f)
        bass += (audio.bass - bass) * ease
        mid += (audio.mid - mid) * ease

        depth += dt * (1.6 + bass * 2.2)
        if (depth > 20000.0) depth -= 20000.0

        // Follow the bending path, and bank gently into the turns.
        val camX = pathX(depth)
        val camY = pathY(depth)
        val tanX = dPathX(depth)
        val tanY = dPathY(depth)
        roll += ((-tanX * 0.9).toFloat() - roll) * (dt * 1.5f).coerceAtMost(1f)

        GLES20.glClearColor(0f, 0f, 0f, 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
        GLES20.glUseProgram(program)
        GLES20.glUniform2f(uRes, width.toFloat(), height.toFloat())
        GLES20.glUniform1f(uTime, t)
        GLES20.glUniform1f(uDepth, depth.toFloat())
        GLES20.glUniform2f(uCam, camX.toFloat(), camY.toFloat())
        GLES20.glUniform2f(uTan, tanX.toFloat(), tanY.toFloat())
        GLES20.glUniform1f(uRoll, roll)
        GLES20.glUniform1f(uBass, bass)
        GLES20.glUniform1f(uMid, mid)
        GLES20.glEnableVertexAttribArray(aPos)
        GLES20.glVertexAttribPointer(aPos, 2, GLES20.GL_FLOAT, false, 0, quad)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
    }

    // Must match path() in the shader.
    private fun pathX(z: Double) = Math.sin(z * 0.11) * 2.2 + Math.sin(z * 0.047) * 1.5
    private fun pathY(z: Double) = Math.cos(z * 0.083) * 1.4 + Math.sin(z * 0.031) * 1.0
    private fun dPathX(z: Double) = Math.cos(z * 0.11) * 0.242 + Math.cos(z * 0.047) * 0.0705
    private fun dPathY(z: Double) = -Math.sin(z * 0.083) * 0.1162 + Math.cos(z * 0.031) * 0.031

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
uniform vec2 uCam;
uniform vec2 uTan;
uniform float uRoll;
uniform float uBass;
uniform float uMid;

// The centre line of the tunnel: gentle bends left, right, up and down.
vec2 path(float z) {
  return vec2(sin(z * 0.11) * 2.2 + sin(z * 0.047) * 1.5,
              cos(z * 0.083) * 1.4 + sin(z * 0.031) * 1.0);
}

float hash(vec2 p) {
  vec3 p3 = fract(vec3(p.xyx) * 0.1031);
  p3 += dot(p3, p3.yzx + 33.33);
  return fract((p3.x + p3.y) * p3.z);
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

// Rock surface: big lumps, sharp ridged cracks and fine grit.
float rock(vec2 uv) {
  float big = noise(uv, 8.0);
  float cracks = 1.0 - abs(noise(uv * 2.0, 16.0) * 2.0 - 1.0);
  float grit = noise(uv * 4.0, 32.0);
  return big * 0.55 + cracks * 0.3 + grit * 0.15;
}

void main() {
  vec2 p = (gl_FragCoord.xy - 0.5 * uRes) / uRes.y;
  float cr = cos(uRoll);
  float sr = sin(uRoll);
  p = vec2(cr * p.x - sr * p.y, sr * p.x + cr * p.y);

  // Work out how far down the bending tunnel this pixel is looking.
  float z = 1.0 / max(length(p), 0.001);
  for (int i = 0; i < 5; i++) {
    vec2 bend = (path(uDepth + z) - uCam - uTan * z) / z;
    z = clamp(1.0 / max(length(p - bend), 0.001), 0.05, 60.0);
  }
  vec2 centre = (path(uDepth + z) - uCam - uTan * z) / z;
  vec2 q = p - centre;
  float around = atan(q.y, q.x) / 6.28318 + 0.5;
  vec2 uv = vec2(around * 8.0, (uDepth + z) * 1.1);

  // Lumpy rock lit by a lamp: bumps catch the light, crevices go dark.
  float h = rock(uv);
  float hx = rock(uv + vec2(0.05, 0.0));
  float hy = rock(uv + vec2(0.0, 0.05));
  float light = clamp(0.6 + (h - hx) * 6.0 + (h - hy) * 4.0, 0.15, 1.6);

  vec3 stone = mix(vec3(0.24, 0.21, 0.19), vec3(0.52, 0.44, 0.34), smoothstep(0.25, 0.8, h));
  stone = mix(stone, vec3(0.42, 0.40, 0.38), noise(uv * 0.5, 4.0) * 0.4);
  vec3 col = stone * light;
  col *= smoothstep(0.12, 0.55, h) * 0.8 + 0.2;

  // The lamp fades with distance; the beat adds a soft warm glow nearby.
  col *= 1.6 / (1.0 + z * z * 0.04);
  col += vec3(0.20, 0.10, 0.03) * uBass / (1.0 + z * 0.5);
  col *= 1.0 + vec3(0.06, 0.03, -0.03) * uMid;

  // Fog that hides the far end and slowly drifts through colours.
  vec3 fogCol = vec3(0.16, 0.20, 0.26) + 0.10 * cos(vec3(0.0, 2.0, 4.0) + uTime * 0.04);
  float fog = 1.0 - exp(-z * 0.11);
  col = mix(col, fogCol, fog);
  gl_FragColor = vec4(col, 1.0);
}
"""
    }
}

/**
 * Flying through stars. Bass pushes the speed (and stretches the stars into streaks),
 * mid slowly turns the view, treble makes the stars sparkle and shifts their colour.
 */
private class StarfieldRenderer(private val audio: AudioLevels) : GLSurfaceView.Renderer {

    private val count = 900
    private val sx = FloatArray(count)
    private val sy = FloatArray(count)
    private val sz = FloatArray(count)
    private val tint = FloatArray(count)
    private val twinkle = FloatArray(count)
    private val random = java.util.Random()

    // Per vertex: x, y, r, g, b, a, size
    private val lines: FloatBuffer = ByteBuffer.allocateDirect(count * 2 * 7 * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
    private val points: FloatBuffer = ByteBuffer.allocateDirect(count * 7 * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()

    private var program = 0
    private var aPos = 0
    private var aColour = 0
    private var aSize = 0
    private var aspect = 1f
    private var bass = 0f
    private var mid = 0f
    private var treble = 0f
    private var speed = 0.3f
    private var angle = 0f
    private var hue = 0f
    private var last = System.nanoTime()

    init {
        for (i in 0 until count) respawn(i, random.nextFloat())
    }

    private fun respawn(i: Int, z: Float) {
        // Spread across the view, never exactly in the centre.
        var x: Float
        var y: Float
        do {
            x = random.nextFloat() * 2f - 1f
            y = random.nextFloat() * 2f - 1f
        } while (x * x + y * y < 0.0025f)
        sx[i] = x * 1.6f
        sy[i] = y * 1.6f
        sz[i] = 0.02f + z * 0.98f
        tint[i] = random.nextFloat()
        twinkle[i] = random.nextFloat() * 6.28f
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        val v = compile(GLES20.GL_VERTEX_SHADER, VERTEX)
        val f = compile(GLES20.GL_FRAGMENT_SHADER, FRAGMENT)
        program = GLES20.glCreateProgram()
        GLES20.glAttachShader(program, v)
        GLES20.glAttachShader(program, f)
        GLES20.glLinkProgram(program)
        aPos = GLES20.glGetAttribLocation(program, "aPos")
        aColour = GLES20.glGetAttribLocation(program, "aColour")
        aSize = GLES20.glGetAttribLocation(program, "aSize")
        last = System.nanoTime()
    }

    override fun onSurfaceChanged(gl: GL10?, w: Int, h: Int) {
        GLES20.glViewport(0, 0, w, h)
        aspect = if (h > 0) w.toFloat() / h else 1f
    }

    private fun compile(type: Int, source: String): Int {
        val shader = GLES20.glCreateShader(type)
        GLES20.glShaderSource(shader, source)
        GLES20.glCompileShader(shader)
        return shader
    }

    override fun onDrawFrame(gl: GL10?) {
        audio.tick()
        val now = System.nanoTime()
        val dt = ((now - last) / 1e9).toFloat().coerceIn(0f, 0.1f)
        last = now

        val ease = (dt * 3f).coerceAtMost(1f)
        bass += (audio.bass - bass) * ease
        mid += (audio.mid - mid) * ease
        treble += (audio.treble - treble) * (dt * 6f).coerceAtMost(1f)

        // Speed eases towards a target set by the bass, so beats feel like a surge forwards.
        val target = 0.22f + bass * 1.5f
        speed += (target - speed) * (dt * 2f).coerceAtMost(1f)
        angle += dt * (0.03f + mid * 0.25f)
        hue += dt * (0.02f + treble * 0.2f)

        val c = Math.cos(angle.toDouble()).toFloat()
        val s = Math.sin(angle.toDouble()).toFloat()
        val move = speed * dt
        val streak = (speed * 0.08f).coerceIn(0.004f, 0.12f)

        lines.position(0)
        points.position(0)
        for (i in 0 until count) {
            sz[i] -= move
            if (sz[i] <= 0.02f) respawn(i, 1f)
            val z = sz[i]
            val zTail = (z + streak).coerceAtMost(1.05f)
            val rx = sx[i] * c - sy[i] * s
            val ry = sx[i] * s + sy[i] * c

            val hx = rx / z / aspect
            val hy = ry / z
            val tx = rx / zTail / aspect
            val ty = ry / zTail

            // Near stars are bright; far ones fade in out of the black.
            val near = 1f - z
            val fade = (near * 1.4f).coerceIn(0f, 1f)
            val sparkle = 0.75f + 0.25f * Math.sin((twinkle[i] + now / 1e9 * 3.0)).toFloat() * treble * 4f
            val bright = (fade * fade * sparkle.coerceIn(0.4f, 1.3f)).coerceIn(0f, 1f)

            // Mostly white-blue, with some stars tinted by a slowly drifting colour.
            val t = (tint[i] + hue) % 1f
            val colourAmount = if (tint[i] > 0.7f) 0.35f + treble * 0.6f else 0.08f
            val r = mix(0.85f, 0.5f + 0.5f * Math.cos((t * 6.283f).toDouble()).toFloat(), colourAmount)
            val g = mix(0.9f, 0.5f + 0.5f * Math.cos((t * 6.283f - 2.094f).toDouble()).toFloat(), colourAmount)
            val b = mix(1f, 0.5f + 0.5f * Math.cos((t * 6.283f + 2.094f).toDouble()).toFloat(), colourAmount)

            lines.put(hx).put(hy).put(r).put(g).put(b).put(bright).put(1f)
            lines.put(tx).put(ty).put(r).put(g).put(b).put(0f).put(1f)
            points.put(hx).put(hy).put(r).put(g).put(b).put(bright).put(1f + near * near * 3f)
        }

        GLES20.glClearColor(0f, 0f, 0.015f, 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE)
        GLES20.glUseProgram(program)
        GLES20.glEnableVertexAttribArray(aPos)
        GLES20.glEnableVertexAttribArray(aColour)
        GLES20.glEnableVertexAttribArray(aSize)

        draw(lines, GLES20.GL_LINES, count * 2)
        draw(points, GLES20.GL_POINTS, count)
    }

    private fun draw(buffer: FloatBuffer, kind: Int, vertices: Int) {
        val stride = 7 * 4
        buffer.position(0)
        GLES20.glVertexAttribPointer(aPos, 2, GLES20.GL_FLOAT, false, stride, buffer)
        buffer.position(2)
        GLES20.glVertexAttribPointer(aColour, 4, GLES20.GL_FLOAT, false, stride, buffer)
        buffer.position(6)
        GLES20.glVertexAttribPointer(aSize, 1, GLES20.GL_FLOAT, false, stride, buffer)
        GLES20.glDrawArrays(kind, 0, vertices)
    }

    private fun mix(a: Float, b: Float, t: Float) = a + (b - a) * t

    companion object {
        private const val VERTEX = """
attribute vec2 aPos;
attribute vec4 aColour;
attribute float aSize;
varying vec4 vColour;
void main() {
  vColour = aColour;
  gl_PointSize = aSize;
  gl_Position = vec4(aPos, 0.0, 1.0);
}
"""

        private const val FRAGMENT = """
precision mediump float;
varying vec4 vColour;
void main() {
  gl_FragColor = vColour;
}
"""
    }
}
