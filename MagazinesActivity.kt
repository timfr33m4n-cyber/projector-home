package com.projectorhome.launcher

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/** The Magazines tile: your library of archive.org magazines, plus search. */
class MagazinesActivity : Activity() {

    private lateinit var store: MagazineStore
    private lateinit var scroll: ScrollView
    private lateinit var grid: LinearLayout
    private lateinit var heading: TextView
    private lateinit var subtitle: TextView
    private lateinit var focusedLabel: TextView
    private val handler = Handler(Looper.getMainLooper())
    private val executor: ExecutorService = Executors.newFixedThreadPool(3)
    private val covers = HashMap<String, Bitmap>()
    private val tiles = HashMap<String, View>()
    private var firstTile: View? = null

    /** Not null while search results are showing. */
    private var results: List<Magazine>? = null
    private var lastSignature = ""
    private var lastFocusedKey: String? = null
    private var tileW = 0
    private var tileH = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = MagazineStore(this)

        scroll = ScrollView(this)
        scroll.isVerticalScrollBarEnabled = false
        scroll.isFillViewport = true
        scroll.clipChildren = false
        scroll.background = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(0xFF2A1F17.toInt(), 0xFF120E0B.toInt())
        )
        val content = LinearLayout(this)
        content.orientation = LinearLayout.VERTICAL
        content.setPadding(dp(56), dp(36), dp(56), dp(48))
        content.clipChildren = false
        content.clipToPadding = false
        scroll.addView(content, ViewGroup.LayoutParams(MATCH, WRAP))

        heading = text(34f)
        content.addView(heading)
        subtitle = text(16f)
        subtitle.alpha = 0.8f
        subtitle.setPadding(0, dp(4), 0, dp(8))
        content.addView(subtitle)
        focusedLabel = text(22f)
        focusedLabel.maxLines = 1
        focusedLabel.ellipsize = TextUtils.TruncateAt.END
        focusedLabel.setPadding(0, dp(4), 0, dp(14))
        content.addView(focusedLabel, LinearLayout.LayoutParams(MATCH, WRAP))
        grid = LinearLayout(this)
        grid.orientation = LinearLayout.VERTICAL
        grid.clipChildren = false
        grid.clipToPadding = false
        content.addView(grid, LinearLayout.LayoutParams(MATCH, WRAP))
        setContentView(scroll)

        val cols = COLUMNS
        val gap = dp(22)
        val available = resources.displayMetrics.widthPixels - dp(56) * 2
        tileW = (available - gap * (cols - 1)) / cols
        tileH = (tileW * 1.42f).toInt()
    }

    override fun onResume() {
        super.onResume()
        Transfer.listener = { kind -> if (kind == "magazines" && results == null) build(force = true) }
        build(force = false)
        val appContext = applicationContext
        executor.execute { PageImages.trim(appContext) }
    }

    override fun onPause() {
        super.onPause()
        Transfer.listener = null
    }

    override fun onDestroy() {
        executor.shutdownNow()
        super.onDestroy()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (keyCode == KeyEvent.KEYCODE_BACK && results != null) {
            // Leave search results and go back to the library.
            results = null
            lastFocusedKey = null
            build(force = true)
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    private fun text(size: Float): TextView {
        val tv = TextView(this)
        tv.textSize = size
        tv.setTextColor(Color.WHITE)
        tv.setShadowLayer(6f, 0f, 2f, Color.BLACK)
        return tv
    }

    // ---------- Grid ----------

    private fun build(force: Boolean) {
        val showing = results
        val items = showing ?: store.all()
        val signature = (if (showing != null) "R:" else "L:") +
            items.joinToString(",") { it.id + "@" + store.lastSpread(it.id) }
        if (!force && signature == lastSignature) return
        lastSignature = signature

        grid.removeAllViews()
        tiles.clear()
        firstTile = null

        if (showing != null) {
            heading.text = "Search results"
            subtitle.text = if (items.isEmpty()) "Nothing found. Press BACK and try different words."
            else "OK adds a magazine to your library.      BACK returns to your library."
        } else {
            heading.text = "Magazines"
            val address = Transfer.address()
            val add = if (address != null) "Use Search, or paste archive.org links on the Wi-Fi page ($address → Magazines)."
            else "Use Search to find magazines on archive.org."
            subtitle.text = if (items.isEmpty()) add else "$add      Hold OK on a cover for options."
        }

        val views = ArrayList<View>()
        if (showing == null) views.add(searchTile())
        items.forEach { views.add(coverTile(it, isResult = showing != null)) }

        val gap = dp(22)
        views.chunked(COLUMNS).forEach { rowViews ->
            val row = LinearLayout(this)
            row.orientation = LinearLayout.HORIZONTAL
            row.clipChildren = false
            row.clipToPadding = false
            rowViews.forEachIndexed { i, v ->
                val lp = LinearLayout.LayoutParams(tileW, tileH)
                if (i < COLUMNS - 1) lp.marginEnd = gap
                row.addView(v, lp)
            }
            val rowParams = LinearLayout.LayoutParams(MATCH, WRAP)
            rowParams.bottomMargin = gap
            grid.addView(row, rowParams)
        }

        val target = lastFocusedKey?.let { tiles[it] } ?: firstTile
        target?.requestFocus()
        if (target == firstTile) scroll.scrollTo(0, 0)
    }

    private fun baseTile(key: String, label: String): FrameLayout {
        val tile = FrameLayout(this)
        tile.isFocusable = true
        tile.isClickable = true
        tile.background = getDrawable(R.drawable.tile_bg)
        tile.setPadding(dp(4), dp(4), dp(4), dp(4))
        tile.setOnFocusChangeListener { v, hasFocus ->
            val scale = if (hasFocus) 1.08f else 1f
            v.animate().scaleX(scale).scaleY(scale).setDuration(150).start()
            v.translationZ = if (hasFocus) dp(8).toFloat() else 0f
            if (hasFocus) {
                lastFocusedKey = key
                focusedLabel.text = label
            }
        }
        tiles[key] = tile
        if (firstTile == null) firstTile = tile
        return tile
    }

    private fun searchTile(): View {
        val tile = baseTile(KEY_SEARCH, "Search archive.org for magazines")
        val image = ImageView(this)
        image.scaleType = ImageView.ScaleType.FIT_XY
        image.setImageDrawable(BannerDrawable("🔍", "Search", 0xFF6D4C41.toInt(), 0xFF3E2723.toInt()))
        tile.addView(image, FrameLayout.LayoutParams(MATCH, MATCH))
        tile.setOnClickListener { askSearch() }
        return tile
    }

    private fun coverTile(m: Magazine, isResult: Boolean): View {
        val spread = store.lastSpread(m.id)
        val dateText = if (m.date.isNotEmpty()) "  (" + m.date + ")" else ""
        val tile = baseTile(m.id, m.title + dateText)

        val image = ImageView(this)
        image.scaleType = ImageView.ScaleType.CENTER_CROP
        image.setBackgroundColor(0xFF2B2622.toInt())
        tile.addView(image, FrameLayout.LayoutParams(MATCH, MATCH))

        val caption = TextView(this)
        caption.textSize = 13f
        caption.setTextColor(Color.WHITE)
        caption.setBackgroundColor(0xBB000000.toInt())
        caption.maxLines = 3
        caption.ellipsize = TextUtils.TruncateAt.END
        caption.setPadding(dp(8), dp(5), dp(8), dp(6))
        caption.text = when {
            isResult -> m.title + dateText
            spread > 0 -> m.title + "\nContinue from page " + (2 * spread)
            else -> m.title
        }
        tile.addView(caption, FrameLayout.LayoutParams(MATCH, WRAP, Gravity.BOTTOM))

        loadCover(m.id, image)
        if (isResult) {
            tile.setOnClickListener { addFromSearch(m) }
        } else {
            tile.setOnClickListener { openReader(m.id) }
            tile.setOnLongClickListener {
                showOptions(m)
                true
            }
            tile.setOnKeyListener { _, keyCode, event ->
                if (keyCode == KeyEvent.KEYCODE_MENU && event.action == KeyEvent.ACTION_UP) {
                    showOptions(m)
                    true
                } else {
                    false
                }
            }
        }
        return tile
    }

    private fun loadCover(id: String, image: ImageView) {
        val cached = covers[id]
        if (cached != null) {
            image.setImageBitmap(cached)
            return
        }
        image.tag = id
        val width = tileW
        executor.execute {
            val bitmap = PageImages.load(this, Archive.coverUrl(id), width, false)
            handler.post {
                if (bitmap != null) {
                    covers[id] = bitmap
                    if (image.tag == id) image.setImageBitmap(bitmap)
                }
            }
        }
    }

    // ---------- Actions ----------

    private fun openReader(id: String) {
        startActivity(Intent(this, MagazineReaderActivity::class.java).putExtra(MagazineReaderActivity.EXTRA_ID, id))
    }

    private fun showOptions(m: Magazine) {
        val labels = arrayOf("Read", "Start from the beginning", "Remove from library")
        AlertDialog.Builder(this, DIALOG_THEME)
            .setTitle(m.title)
            .setItems(labels) { _, which ->
                when (which) {
                    0 -> openReader(m.id)
                    1 -> {
                        store.setLastSpread(m.id, 0)
                        openReader(m.id)
                    }
                    2 -> {
                        store.remove(m.id)
                        lastFocusedKey = null
                        build(force = true)
                    }
                }
            }
            .show()
    }

    private fun askSearch() {
        val input = EditText(this)
        input.hint = "e.g. TV Times 1986"
        input.setSingleLine()
        input.imeOptions = EditorInfo.IME_ACTION_SEARCH
        val box = FrameLayout(this)
        box.setPadding(dp(24), dp(8), dp(24), 0)
        box.addView(input)
        val dialog = AlertDialog.Builder(this, DIALOG_THEME)
            .setTitle("Search archive.org")
            .setView(box)
            .setPositiveButton("Search", null)
            .setNegativeButton("Cancel", null)
            .create()
        val search = {
            val query = input.text.toString().trim()
            if (query.length >= 2) {
                dialog.dismiss()
                runSearch(query)
            } else {
                Toast.makeText(this, "Type at least 2 letters", Toast.LENGTH_SHORT).show()
            }
        }
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener { search() }
        }
        input.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEARCH || actionId == EditorInfo.IME_ACTION_DONE) {
                search()
                true
            } else {
                false
            }
        }
        dialog.show()
    }

    private fun runSearch(query: String) {
        Toast.makeText(this, "Searching archive.org…", Toast.LENGTH_SHORT).show()
        executor.execute {
            val found: List<Magazine>? = try {
                Archive.search(query)
            } catch (e: Exception) {
                null
            }
            handler.post {
                if (isFinishing) return@post
                if (found == null) {
                    Toast.makeText(this, "Couldn't search. Check the internet connection.", Toast.LENGTH_LONG).show()
                } else {
                    results = found
                    lastFocusedKey = null
                    build(force = true)
                }
            }
        }
    }

    private fun addFromSearch(m: Magazine) {
        Toast.makeText(this, "Adding " + m.title + "…", Toast.LENGTH_SHORT).show()
        executor.execute {
            val message = try {
                val full = Archive.lookup(m.id)
                store.add(full)
                "Added to your library: " + full.title
            } catch (e: MagazineUnavailable) {
                e.message ?: "That item can't be shown"
            } catch (e: Exception) {
                "Couldn't reach archive.org. Check the internet connection."
            }
            handler.post {
                if (!isFinishing) Toast.makeText(this, message, Toast.LENGTH_LONG).show()
            }
        }
    }

    companion object {
        private const val COLUMNS = 6
        private const val KEY_SEARCH = "__search"
    }
}
