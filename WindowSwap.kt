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
import android.view.Gravity
import android.view.KeyEvent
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
        web.evaluateJavascript(SOUND_JS.replace("__ON__", if (on) "true" else "false"), null)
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
            onLoaded = { view -> WindowSwapWeb.setSound(view, prefs.windowSwapSound) }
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
        web?.let { WindowSwapWeb.setSound(it, on) }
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
