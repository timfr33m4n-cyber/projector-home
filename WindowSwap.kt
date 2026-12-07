package com.projectorhome.launcher

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.TextView
import android.widget.Toast
import org.json.JSONObject
import org.json.JSONTokener

/** Shared helpers for showing WindowSwap (https://www.window-swap.com/Window) inside the app. */
object WindowSwapWeb {
    /** Each time this page loads it shows a random window, so reloading it = a new window. */
    const val URL = "https://www.window-swap.com/Window"

    /**
     * Turns the page's sound on or off, and keeps it that way for videos that start later.
     * __ON__ is replaced with true or false. (No dollar signs allowed in here.)
     */
    private const val SOUND_JS = """
(function (on) {
  window.phSound = on;
  function apply() {
    var e = document.querySelectorAll('video, audio');
    for (var i = 0; i < e.length; i++) {
      e[i].muted = !window.phSound;
      if (window.phSound) { e[i].volume = 1; }
    }
  }
  apply();
  if (!window.phWatch) {
    window.phWatch = new MutationObserver(apply);
    window.phWatch.observe(document.documentElement, { childList: true, subtree: true });
    document.addEventListener('play', apply, true);
    document.addEventListener('loadeddata', apply, true);
  }
})(__ON__);
"""

    /**
     * Embedded players from other sites (YouTube, Vimeo) can't be reached directly,
     * so ask them nicely using their own messaging, and stop them starting muted.
     */
    private const val FRAMES_JS = """
(function (on) {
  var f = document.querySelectorAll('iframe');
  for (var i = 0; i < f.length; i++) {
    var s = f[i].src || '';
    var w = f[i].contentWindow;
    if (s.indexOf('youtube') >= 0) {
      if (on && s.indexOf('mute=1') >= 0) {
        var n = s.replace('mute=1', 'mute=0');
        if (n.indexOf('enablejsapi=1') < 0) { n += (n.indexOf('?') >= 0 ? '&' : '?') + 'enablejsapi=1'; }
        f[i].src = n;
      }
      if (w) {
        w.postMessage(JSON.stringify({ event: 'command', func: on ? 'unMute' : 'mute', args: [] }), '*');
        if (on) { w.postMessage(JSON.stringify({ event: 'command', func: 'setVolume', args: [100] }), '*'); }
      }
    } else if (s.indexOf('vimeo') >= 0) {
      if (on && s.indexOf('muted=1') >= 0) { f[i].src = s.replace('muted=1', 'muted=0'); }
      if (w) {
        w.postMessage(JSON.stringify({ method: 'setMuted', value: !on }), '*');
        if (on) { w.postMessage(JSON.stringify({ method: 'setVolume', value: 1 }), '*'); }
      }
    }
  }
})(__ON__);
"""

    /** Reports what's playing on the page and where a sound/mute button is, as JSON text. */
    private const val INSPECT_JS = """
(function () {
  var r = { videos: 0, unmuted: 0, frames: [], button: null, width: window.innerWidth };
  var v = document.querySelectorAll('video, audio');
  r.videos = v.length;
  for (var i = 0; i < v.length; i++) { if (!v[i].muted && v[i].volume > 0) { r.unmuted++; } }
  var f = document.querySelectorAll('iframe');
  for (var j = 0; j < f.length; j++) { r.frames.push((f[j].src || '').slice(0, 120)); }
  var words = ['unmute', 'sound', 'volume', 'mute', 'audio', 'speaker'];
  var els = document.querySelectorAll('button, [role=button], [aria-label], [title], [class*=mute], [class*=sound], [class*=volume], [class*=audio], [id*=mute], [id*=sound], [id*=volume]');
  for (var k = 0; k < els.length && !r.button; k++) {
    var e = els[k];
    var cls = (typeof e.className == 'string') ? e.className : '';
    var label = ((e.getAttribute('aria-label') || '') + ' ' + (e.getAttribute('title') || '') + ' ' + (e.id || '') + ' ' + cls).toLowerCase();
    for (var w = 0; w < words.length; w++) {
      if (label.indexOf(words[w]) >= 0) {
        var b = e.getBoundingClientRect();
        if (b.width > 0 && b.height > 0) {
          r.button = { x: b.left + b.width / 2, y: b.top + b.height / 2, label: label.replace(/\s+/g, ' ').trim().slice(0, 50) };
        }
        break;
      }
    }
  }
  return JSON.stringify(r);
})();
"""

    /** What the page reported, for deciding how to turn the sound on. */
    class PageMedia(
        val videos: Int,
        val unmuted: Int,
        val frames: List<String>,
        val buttonX: Float,
        val buttonY: Float,
        val buttonLabel: String?,
        val pageWidth: Int
    ) {
        val hasKnownPlayer: Boolean get() = frames.any { it.contains("youtube") || it.contains("vimeo") }

        fun summary(): String {
            val players = if (frames.isEmpty()) "none" else frames.joinToString(", ") { f ->
                when {
                    f.contains("youtube") -> "YouTube"
                    f.contains("vimeo") -> "Vimeo"
                    f.isEmpty() -> "blank"
                    else -> f.substringAfter("//").substringBefore("/")
                }
            }
            return "Videos: " + videos + " (" + unmuted + " with sound)     Embedded players: " + players +
                "     Sound button: " + (buttonLabel ?: "not found")
        }
    }

    fun inspect(web: WebView, result: (PageMedia?) -> Unit) {
        web.evaluateJavascript(INSPECT_JS) { raw ->
            val media = try {
                val text = JSONTokener(raw).nextValue() as String
                val o = JSONObject(text)
                val framesArr = o.optJSONArray("frames")
                val frames = ArrayList<String>()
                if (framesArr != null) for (i in 0 until framesArr.length()) frames.add(framesArr.optString(i))
                val button = o.optJSONObject("button")
                PageMedia(
                    o.optInt("videos"),
                    o.optInt("unmuted"),
                    frames,
                    button?.optDouble("x")?.toFloat() ?: -1f,
                    button?.optDouble("y")?.toFloat() ?: -1f,
                    button?.optString("label"),
                    o.optInt("width")
                )
            } catch (e: Exception) {
                null
            }
            result(media)
        }
    }

    /** Presses a spot on the page with a genuine tap, which a site can't tell from a real finger. */
    fun tap(web: WebView, media: PageMedia) {
        if (media.buttonX < 0f || media.pageWidth <= 0 || web.width <= 0) return
        val factor = web.width.toFloat() / media.pageWidth
        val x = media.buttonX * factor
        val y = media.buttonY * factor
        val t = SystemClock.uptimeMillis()
        val down = MotionEvent.obtain(t, t, MotionEvent.ACTION_DOWN, x, y, 0)
        val up = MotionEvent.obtain(t, t + 60, MotionEvent.ACTION_UP, x, y, 0)
        web.dispatchTouchEvent(down)
        web.dispatchTouchEvent(up)
        down.recycle()
        up.recycle()
    }

    /** Returns null if this projector has no working web engine. */
    @SuppressLint("SetJavaScriptEnabled")
    fun create(context: Context, onFailed: () -> Unit, onLoaded: (WebView) -> Unit): WebView? = try {
        val web = WebView(context)
        val settings = web.settings
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.mediaPlaybackRequiresUserGesture = false
        settings.useWideViewPort = true
        settings.loadWithOverviewMode = true
        web.setBackgroundColor(Color.BLACK)
        web.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView?, url: String?) {
                if (view != null) onLoaded(view)
            }

            override fun onReceivedError(view: WebView?, request: WebResourceRequest?, error: WebResourceError?) {
                if (request?.isForMainFrame == true) onFailed()
            }
        }
        web.webChromeClient = WebChromeClient()
        web.loadUrl(URL)
        web
    } catch (t: Throwable) {
        null
    }

    /** Opens a new window by reloading the page, which picks a random window each time. */
    fun newWindow(web: WebView) {
        web.loadUrl(URL)
    }

    fun setSound(web: WebView, on: Boolean) {
        val value = if (on) "true" else "false"
        web.evaluateJavascript(SOUND_JS.replace("__ON__", value), null)
        web.evaluateJavascript(FRAMES_JS.replace("__ON__", value), null)
    }

    fun openInBrowser(context: Context) {
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(URL)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: Exception) {
            Toast.makeText(context, "No web browser found", Toast.LENGTH_LONG).show()
        }
    }
}

/** The WindowSwap tile: the site full screen, controlled with the remote. */
class WindowSwapActivity : Activity() {

    private lateinit var prefs: Prefs
    private var web: WebView? = null
    private lateinit var hint: TextView
    private val handler = Handler(Looper.getMainLooper())
    private val autoSwap = Runnable {
        swap()
        scheduleSwap()
    }
    private val hideHint = Runnable { hint.animate().alpha(0f).setDuration(600).start() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        val w = WindowSwapWeb.create(
            this,
            onFailed = {
                showHint("Couldn't load WindowSwap. Check the internet connection, then press OK to try again.", 10000)
            },
            onLoaded = { view -> onPageLoaded(view) }
        )
        if (w == null) {
            WindowSwapWeb.openInBrowser(this)
            finish()
            return
        }
        web = w
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val root = FrameLayout(this)
        root.setBackgroundColor(Color.BLACK)
        root.addView(w, FrameLayout.LayoutParams(MATCH, MATCH))
        hint = TextView(this)
        hint.textSize = 18f
        hint.setTextColor(Color.WHITE)
        hint.setBackgroundColor(0xAA000000.toInt())
        hint.setPadding(dp(20), dp(8), dp(20), dp(8))
        val hintParams = FrameLayout.LayoutParams(WRAP, WRAP, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL)
        hintParams.bottomMargin = dp(40)
        root.addView(hint, hintParams)
        setContentView(root)

        showHint("OK   new window          ▲ ▼   sound on / off          BACK   home", 6000)
        scheduleSwap()
    }

    private var tappedThisPage = false

    private fun onPageLoaded(view: WebView) {
        tappedThisPage = false
        WindowSwapWeb.setSound(view, prefs.windowSwapSound)
        // Players often start a moment after the page loads, so check again shortly.
        handler.removeCallbacks(checkSound)
        handler.postDelayed(checkSound, 3000)
        handler.postDelayed(checkSound, 7000)
    }

    private val checkSound = Runnable {
        val w = web
        if (w != null && prefs.windowSwapSound) {
            WindowSwapWeb.setSound(w, true)
            WindowSwapWeb.inspect(w) { media ->
                // If nothing on the page is playing with sound and there's no YouTube/Vimeo player
                // we can talk to, press the site's own sound button (once per window).
                if (media != null && media.unmuted == 0 && !media.hasKnownPlayer &&
                    media.buttonLabel != null && !tappedThisPage
                ) {
                    tappedThisPage = true
                    WindowSwapWeb.tap(w, media)
                }
            }
        }
    }

    private fun showDiagnostics() {
        val w = web ?: return
        WindowSwapWeb.inspect(w) { media ->
            showHint(media?.summary() ?: "Couldn't inspect the page", 12000)
        }
    }

    private fun showHint(text: String, millis: Long) {
        hint.text = text
        hint.visibility = View.VISIBLE
        hint.animate().cancel()
        hint.alpha = 1f
        handler.removeCallbacks(hideHint)
        handler.postDelayed(hideHint, millis)
    }

    private fun scheduleSwap() {
        handler.removeCallbacks(autoSwap)
        val minutes = prefs.windowSwapMinutes
        if (minutes > 0) handler.postDelayed(autoSwap, minutes * 60_000L)
    }

    private fun swap() {
        val w = web ?: return
        WindowSwapWeb.newWindow(w)
    }

    private fun toggleSound() {
        val on = !prefs.windowSwapSound
        prefs.windowSwapSound = on
        web?.let {
            WindowSwapWeb.setSound(it, on)
            if (on) {
                tappedThisPage = false
                handler.postDelayed(checkSound, 1500)
            }
        }
        showHint(if (on) "🔊   Sound on" else "🔇   Sound off", 2500)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        when (event.keyCode) {
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER,
            KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_MEDIA_NEXT -> {
                if (event.action == KeyEvent.ACTION_UP) {
                    swap()
                    scheduleSwap()
                }
                return true
            }
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN,
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_MEDIA_PLAY, KeyEvent.KEYCODE_MEDIA_PAUSE -> {
                if (event.action == KeyEvent.ACTION_UP) toggleSound()
                return true
            }
            KeyEvent.KEYCODE_MENU, KeyEvent.KEYCODE_INFO -> {
                if (event.action == KeyEvent.ACTION_UP) showDiagnostics()
                return true
            }
            KeyEvent.KEYCODE_BACK -> {
                if (event.action == KeyEvent.ACTION_UP) finish()
                return true
            }
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onResume() {
        super.onResume()
        web?.onResume()
    }

    override fun onPause() {
        super.onPause()
        web?.onPause()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        web?.destroy()
        web = null
        super.onDestroy()
    }
}
