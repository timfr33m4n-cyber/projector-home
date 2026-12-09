package com.projectorhome.launcher

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

/** The Retro Games section: one tile per machine, plus setup help. */
class RetroGamesActivity : Activity() {

    private lateinit var status: TextView
    private var firstTile: FrameLayout? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setPadding(dp(64), dp(48), dp(64), dp(48))
        root.background = MachineCollage()
        root.clipChildren = false
        root.clipToPadding = false

        val heading = text(40f)
        heading.text = "Retro Games"
        root.addView(heading)
        status = text(17f)
        status.alpha = 0.85f
        status.setPadding(0, dp(6), 0, dp(28))
        root.addView(status)

        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.clipChildren = false
        row.clipToPadding = false
        val gap = dp(24)
        val count = Retro.ALL.size
        val tileW = (resources.displayMetrics.widthPixels - dp(64) * 2 - gap * (count - 1)) / count
        val tileH = tileW * 9 / 16

        for (system in Retro.ALL) {
            val banner = when (system.id) {
                "spectrum" -> Banners.spectrum()
                "c16" -> Banners.c16()
                "megadrive" -> Banners.megaDrive()
                "arcade" -> Banners.arcade()
                else -> Banners.snes()
            }
            val tile = tile(banner) {
                startActivity(Intent(this, GamePickerActivity::class.java).putExtra(GamePickerActivity.EXTRA_SYSTEM, system.id))
            }
            val lp = LinearLayout.LayoutParams(tileW, tileH)
            if (system != Retro.ALL.last()) lp.marginEnd = gap
            row.addView(tile, lp)
        }
        root.addView(row)

        val second = LinearLayout(this)
        second.orientation = LinearLayout.HORIZONTAL
        second.clipChildren = false
        second.clipToPadding = false
        second.setPadding(0, gap, 0, 0)
        second.addView(tile(Banners.help()) { showSetup() }, LinearLayout.LayoutParams(tileW, tileH))
        root.addView(second)

        val tips = text(16f)
        tips.alpha = 0.75f
        tips.setPadding(0, dp(28), 0, 0)
        tips.text = "Keyboard: Spectrum and C16 games often need keys to start (for example, press a key or type RUN).\n" +
            "In a game, press the RetroArch menu button (or F1 on a keyboard) for options, and Back to return here."
        root.addView(tips)

        setContentView(root)
        firstTile?.requestFocus()
    }

    override fun onResume() {
        super.onResume()
        val pkg = Retro.retroArchPackage(this)
        status.text = if (pkg != null) "RetroArch found ✓      Choose a machine." else
            "RetroArch isn't installed yet. Open Setup & tips."
    }

    private fun text(size: Float): TextView {
        val tv = TextView(this)
        tv.textSize = size
        tv.setTextColor(Color.WHITE)
        tv.setShadowLayer(6f, 0f, 2f, Color.BLACK)
        return tv
    }

    private fun tile(banner: Drawable, action: () -> Unit): FrameLayout {
        val tile = FrameLayout(this)
        tile.isFocusable = true
        tile.isClickable = true
        tile.background = getDrawable(R.drawable.tile_bg)
        tile.setPadding(dp(4), dp(4), dp(4), dp(4))
        val image = ImageView(this)
        image.scaleType = ImageView.ScaleType.FIT_XY
        image.setImageDrawable(banner)
        tile.addView(image, FrameLayout.LayoutParams(MATCH, MATCH))
        tile.setOnClickListener { action() }
        tile.setOnFocusChangeListener { v, hasFocus ->
            val scale = if (hasFocus) 1.08f else 1f
            v.animate().scaleX(scale).scaleY(scale).setDuration(150).start()
            v.translationZ = if (hasFocus) dp(8).toFloat() else 0f
        }
        if (firstTile == null) firstTile = tile
        return tile
    }

    private fun showSetup() {
        val address = Transfer.address() ?: "the address shown in Launcher settings → Wi-Fi transfer"
        val message = """
1. Install RetroArch (once)
   • In TVBro, go to retroarch.com → Downloads → Android → Download Stable, and install it.
   • Open RetroArch once and allow it access to files when asked.

2. Download the emulators (once)
   • In RetroArch: Main Menu → Online Updater → Core Downloader
   • "Sinclair - ZX Spectrum (Fuse)"
   • "Commodore - C16/Plus/4 (VICE xplus4)"
   • "Sega - MS/GG/MD/CD (Genesis Plus GX)"
   • "Nintendo - SNES / SFC (Snes9x)" (not the 2005 or 2010 versions)
   • "Arcade (FinalBurn Neo)"
   • "Arcade (MAME 2003-Plus)" (a backup for games FinalBurn Neo won't run)

3. Arcade games
   • Each game is one zip with a short name, e.g. pacman.zip, sf2.zip, mslug.zip. Use files from a FinalBurn Neo romset, and don't rename or unzip them.
   • Neo Geo games also need neogeo.zip (the Neo Geo BIOS): upload it with the games. It stays hidden on the shelf.
   • Hold OK on a game to switch it to MAME 2003-Plus if it won't start (MAME 2003-Plus needs files from its own romset).
   • Controls: Select inserts a coin, Start starts the game.

4. Add games from your phone
   • Open $address → Games, pick the machine, and upload game files.
   • Optional: upload a cover picture with the same name as the game (e.g. Manic Miner.tzx + Manic Miner.jpg).
   • Games are stored in Download/ProjectorHome/Games on the projector.

5. Covers
   • Covers are found automatically where possible. Hold OK on a game to choose a different one.
   • Spectrum covers come from the ZXDB / Spectrum Computing database; Mega Drive and SNES from libretro's collection; arcade games show their original flyers.

6. Gamepads
   • Plug in a USB pad, or pair a Bluetooth one in the projector's settings. RetroArch usually sets it up by itself.
   • If buttons are wrong: RetroArch → Settings → Input → Port 1 Controls.

7. Less input lag
   • Projector picture settings: keystone correction 0, motion smoothing / MEMC off, picture enhancements off, game mode on if available.
   • A wired USB keyboard or pad responds fastest.
   • In RetroArch: Settings → Latency → Run-Ahead to Reduce Latency → On (1 frame). Especially good for Mega Drive and SNES.
""".trim()
        AlertDialog.Builder(this, DIALOG_THEME)
            .setTitle("Retro Games: setup & tips")
            .setMessage(message)
            .setPositiveButton("OK", null)
            .show()
    }
}
