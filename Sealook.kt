package com.projectorhome.launcher

import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.TextView
import android.widget.Toast

/**
 * "SEALOOK for Cats": a YouTube live stream shown full screen in our own window,
 * without the YouTube or SmartTube apps.
 */
object Sealook {

    const val TITLE = "SEALOOK for Cats"
    private const val DEFAULT_LINK = "https://www.youtube.com/live/zcxTh36lp34"

    private fun prefs(context: Context) = context.getSharedPreferences("sealook", Context.MODE_PRIVATE)

    fun link(context: Context): String = prefs(context).getString("link", null) ?: DEFAULT_LINK

    /** Pulls the video id out of any kind of YouTube link (live/, watch?v=, youtu.be/, embed/, shorts/). */
    fun videoId(link: String): String? {
        val s = link.trim()
        val patterns = listOf(
            Regex("youtu\\.be/([A-Za-z0-9_-]{11})"),
            Regex("[?&]v=([A-Za-z0-9_-]{11})"),
            Regex("/(?:live|embed|shorts|v)/([A-Za-z0-9_-]{11})")
        )
        for (p in patterns) {
            val m = p.find(s)
            if (m != null) return m.groupValues[1]
        }
        return if (Regex("^[A-Za-z0-9_-]{11}$").matches(s)) s else null
    }

    /** Hold OK / Menu on the tile: live streams sometimes restart with a new link. */
    fun editLink(activity: Activity) {
        val input = EditText(activity)
        input.setText(link(activity))
        input.setSingleLine(true)
        input.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
        input.setSelectAllOnFocus(true)
        AlertDialog.Builder(activity, DIALOG_THEME)
            .setTitle("$TITLE: YouTube link")
            .setMessage("If the stream stops working, it may have restarted with a new link. Paste or type the new one here.")
            .setView(input)
            .setPositiveButton("Save") { _, _ ->
                val text = input.text.toString().trim()
                if (videoId(text) == null) {
                    Toast.makeText(activity, "That doesn't look like a YouTube link.", Toast.LENGTH_LONG).show()
                } else {
                    prefs(activity).edit().putString("link", text).apply()
                    Toast.makeText(activity, "Saved.", Toast.LENGTH_SHORT).show()
                }
            }
            .setNeutralButton("Original link") { _, _ -> prefs(activity).edit().remove("link").apply() }
            .setNegativeButton("Cancel", null)
            .show()
    }

    /** The page we host: YouTube's own player, filling the screen, with sound. No dollar signs in here. */
    const val PLAYER_HTML = """<!DOCTYPE html>
<html><head>
<meta name="viewport" content="width=device-width, initial-scale=1">
<style>
html, body { margin: 0; height: 100%; background: #000; overflow: hidden; }
#p { position: fixed; top: 0; left: 0; width: 100%; height: 100%; border: 0; }
</style>
</head><body>
<div id="p"></div>
<script>
var player = null;
var tag = document.createElement('script');
tag.src = 'https://www.youtube.com/iframe_api';
document.head.appendChild(tag);
function onYouTubeIframeAPIReady() {
  player = new YT.Player('p', {
    videoId: '__ID__',
    width: '100%',
    height: '100%',
    playerVars: { autoplay: 1, controls: 0, rel: 0, modestbranding: 1, iv_load_policy: 3,
                  playsinline: 1, disablekb: 1, fs: 0, origin: '__ORIGIN__' },
    events: {
      onReady: function (e) { e.target.unMute(); e.target.setVolume(100); e.target.playVideo(); PH.ready(); },
      onError: function (e) { PH.error(e.data); },
      onStateChange: function (e) { PH.state(e.data); }
    }
  });
}
setTimeout(function () { if (!player || !player.getPlayerState) { PH.error(-1); } }, 20000);
function phReload() { if (player && player.loadVideoById) { player.loadVideoById('__ID__'); player.unMute(); } }
</script>
</body></html>"""

    /**
     * Plan B, if YouTube won't let the stream be embedded: open the normal mobile YouTube page
     * and hide everything except the video, which fills the screen.
     */
    const val FULLSCREEN_JS = """
(function () {
  var v = document.querySelector('video');
  if (!v) { return 'none'; }
  if (!document.getElementById('phfs')) {
    var s = document.createElement('style');
    s.id = 'phfs';
    s.textContent = 'html, body { overflow: hidden !important; background: #000 !important; } ' +
      'body * { visibility: hidden !important; } ' +
      'video { visibility: visible !important; position: fixed !important; top: 0 !important; left: 0 !important; ' +
      'width: 100vw !important; height: 100vh !important; z-index: 2147483647 !important; ' +
      'object-fit: contain !important; background: #000 !important; }';
    document.head.appendChild(s);
  }
  v.muted = false;
  v.volume = 1;
  if (v.paused) { v.play(); }
  return 'ok';
})();
"""

    const val ORIGIN = "https://projectorhome.app"
}

class SealookActivity : Activity() {

    private var web: WebView? = null
    private lateinit var hint: TextView
    private val handler = Handler(Looper.getMainLooper())
    private var videoId = ""
    private var usingPlanB = false
    private var planBTries = 0
    private val hideHint = Runnable { hint.animate().alpha(0f).setDuration(600).start() }

    private val planBFix = object : Runnable {
        override fun run() {
            val w = web ?: return
            if (!usingPlanB) return
            w.evaluateJavascript(Sealook.FULLSCREEN_JS, null)
            planBTries++
            // Keep reapplying for a while: YouTube's page rebuilds itself as it loads.
            if (planBTries < 30) handler.postDelayed(this, 2000)
        }
    }

    /** Messages from the player page. */
    inner class Bridge {
        @JavascriptInterface
        fun ready() {
            handler.post { showHint("OK   reload          BACK   home", 5000) }
        }

        @JavascriptInterface
        fun error(code: Int) {
            handler.post { if (!usingPlanB) startPlanB(code) }
        }

        @JavascriptInterface
        fun state(code: Int) {
            // 0 = ended: a live stream that has finished.
            if (code == 0) handler.post { showHint("The stream has ended. If it restarted with a new link, hold OK on the tile to change it.", 12000) }
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        videoId = Sealook.videoId(Sealook.link(this)) ?: ""

        val w = try {
            WebView(this)
        } catch (e: Exception) {
            null
        }
        if (w == null || videoId.isEmpty()) {
            Toast.makeText(this, if (w == null) "This projector's web viewer isn't available." else "The saved link isn't a YouTube link. Hold OK on the tile to change it.", Toast.LENGTH_LONG).show()
            finish()
            return
        }
        web = w
        w.setBackgroundColor(Color.BLACK)
        w.isFocusable = false
        val s = w.settings
        s.javaScriptEnabled = true
        s.domStorageEnabled = true
        s.mediaPlaybackRequiresUserGesture = false
        s.loadWithOverviewMode = true
        s.useWideViewPort = true
        w.addJavascriptInterface(Bridge(), "PH")
        w.webChromeClient = WebChromeClient()
        w.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean = false

            override fun onPageFinished(view: WebView, url: String) {
                if (usingPlanB) {
                    handler.removeCallbacks(planBFix)
                    planBTries = 0
                    handler.postDelayed(planBFix, 1500)
                }
            }
        }

        // Skip YouTube's cookie question, which would otherwise cover the picture.
        try {
            val cookies = CookieManager.getInstance()
            cookies.setAcceptCookie(true)
            cookies.setCookie("https://www.youtube.com", "SOCS=CAI; domain=.youtube.com; path=/")
            cookies.setCookie("https://www.youtube.com", "CONSENT=YES+cb; domain=.youtube.com; path=/")
        } catch (e: Exception) {
            // Not important.
        }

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

        showHint("Loading " + Sealook.TITLE + "…", 20000)
        loadPlayer()
    }

    private fun loadPlayer() {
        usingPlanB = false
        val html = Sealook.PLAYER_HTML.replace("__ID__", videoId).replace("__ORIGIN__", Sealook.ORIGIN)
        web?.loadDataWithBaseURL(Sealook.ORIGIN + "/", html, "text/html", "utf-8", null)
    }

    private fun startPlanB(code: Int) {
        val w = web ?: return
        usingPlanB = true
        planBTries = 0
        // A normal phone browser identity, so YouTube shows its mobile page (not the TV one).
        w.settings.userAgentString = "Mozilla/5.0 (Linux; Android 11; Pixel 5) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Mobile Safari/537.36"
        w.loadUrl("https://m.youtube.com/watch?v=" + videoId)
        val why = when (code) {
            101, 150, 152, 153 -> "YouTube won't show this stream in other players, so using the YouTube page instead."
            -1 -> "The player was slow to start, so using the YouTube page instead."
            else -> "Player problem ($code), so using the YouTube page instead."
        }
        showHint(why, 6000)
    }

    private fun showHint(text: String, millis: Long) {
        hint.text = text
        hint.visibility = View.VISIBLE
        hint.animate().cancel()
        hint.alpha = 1f
        handler.removeCallbacks(hideHint)
        handler.postDelayed(hideHint, millis)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val w = web
        if (w != null && event.action == KeyEvent.ACTION_UP) {
            when (event.keyCode) {
                KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                    showHint("Reloading…", 3000)
                    if (usingPlanB) w.reload() else loadPlayer()
                    return true
                }
            }
        }
        // Arrow keys and OK go no further, so nothing on the page gets clicked by accident.
        return when (event.keyCode) {
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER,
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN,
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT -> true
            else -> super.dispatchKeyEvent(event)
        }
    }

    override fun onResume() {
        super.onResume()
        web?.onResume()
    }

    override fun onPause() {
        web?.onPause()
        super.onPause()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        web?.apply {
            loadUrl("about:blank")
            destroy()
        }
        web = null
        super.onDestroy()
    }
}
