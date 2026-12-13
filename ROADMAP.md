# Projector Home: planned features

## v1.1 (built)

### 1. Weather
- Current temperature, conditions icon and today's high/low beside the clock.
- A short forecast for the next few days, shown on the home screen or in a pop-up.
- **Location picker:** a searchable list in Launcher settings. Type a town name with the remote keyboard, pick from matching results (e.g. "Swindon, England, UK"), and it's saved.
- Settings: on/off, °C or °F, location.
- Planned source: Open-Meteo (free, no account or API key, includes town search).
- Refreshes every 30 minutes. If there's no internet, it shows the last reading or hides quietly.

### 2. Screensaver mode
- After a set time with no button presses, the tiles fade away and only the slideshow shows, full-screen, with a small clock (and weather).
- Any button brings the home screen back, without opening anything by accident.
- Settings: on/off, and start after 1, 2, 5, 10 or 15 minutes.
- Music keeps playing during the screensaver.

### 3. Picture sources: Bing daily wallpapers
- A new "Picture source" setting: **My folder** (current behaviour) or **Bing wallpapers**.
- Bing mode downloads the recent daily wallpapers (around the last 8), caches them on the projector, and checks for new ones once a day.
- Optionally shows a small caption with what the picture is.
- Works without a USB stick. Falls back to cached pictures when offline.

### 4. Tile customisation
- **Rename apps:** a new "Rename" option when you hold OK on a tile. Includes "Reset name".
- **Tile size:** Small / Medium / Large in Launcher settings.
- **Number of columns:** 4–8 in Launcher settings, which sets how many tiles fit in each row.

### 5. Wi-Fi transfer
- An upload page served by the launcher (address shown in Launcher settings, e.g. http://192.168.1.50:8080).
- Upload, preview and delete pictures and music from any phone or computer browser on the same Wi-Fi.
- New "Picture source" / "Music source" option: **Wi-Fi uploads**. The slideshow and music update as soon as files arrive.

### Technical notes
- Needs the INTERNET permission (for weather and Bing).
- Existing settings and favourites carry over. Install over the top as usual.

### 1.1.x fixes (built)
- Wi-Fi upload page: the Music tab now lets iPhones pick MP3s from the Files app.

## v1.2 (built)

### 1. Internet radio (its own app tile)
- A separate **Radio** tile on the home screen that opens a full-screen radio player.
- Station search using the free Radio Browser directory (no account): search by name, country or genre, like the weather location search.
- Save favourite stations. A few UK/BBC stations preset to start with.
- Station logo from the directory, and "now playing" track info from the stream where the station provides it.
- Remote: Up/Down to change station, OK for play/pause, hold OK for My stations & search, Left/Right to switch visual mode, Back to exit.
- Background MP3 music pauses while the radio is playing.

### 2. Full-screen visualiser (radio and MP3s)
- **Only starts when you choose it.** Never starts automatically.
- Available from the Radio screen, and for MP3s from the new Visualiser tile on the home screen.
- All four modes, switchable with Left/Right on the remote:
  1. **Ident:** large station logo or album art, clock, and scrolling track/station text along the bottom, like a TV channel ident.
  2. **Graphic EQ:** bouncing frequency bars with peak dots.
  3. **Waveform:** oscilloscope line and/or circular pulsing wave.
  4. **Tunnel:** an original audio-reactive psychedelic tunnel in the spirit of Geiss's Monkey (Winamp). Twisting glowing passageways, colour and speed pulsing to the beat. Monkey itself can't run on Android (closed-source Windows/DirectX), so this is our own version.
- Runs on the graphics chip (OpenGL) for smooth animation, at reduced resolution if the projector struggles.
- Remembers the last mode used.
- Needs the "record audio" permission. Android requires it to let the app see the sound it's playing. Nothing is recorded or sent anywhere.
- **Stretch goal (later):** MilkDrop presets via the open-source projectM engine.

### 3. Version and credits footer
- Bottom-left of the home screen, small and subtle:
  - The version number, e.g. `Projector Home v1.2.15`
  - `Made by Claude and Bimmy ©2026`
- Hidden while the screensaver is showing (the screensaver clock uses that corner).
- Also shown on the About row in Launcher settings.

## v1.3 (built): visualiser polish + WindowSwap

### 1. Waveform mode performance
- Problem: the circular waveform mode is heavy enough to make the scrolling ticker text stutter.
- Likely causes: drawing up to 1,024 waveform points with thick anti-aliased lines, plus 64 separate spectrum lines, every frame on the same thread as the ticker.
- Plan:
  - Thin the waveform to about 256 points and draw the spectrum spokes in one batch.
  - Drop the extra glow pass, or fake it more cheaply.
  - If it's still not smooth, move this mode onto the graphics chip like the Tunnel, which already runs smoothly.
- Goal: the ticker scrolls perfectly smoothly in every mode.

### 2. Tunnel: smoother on the eye
- Remove the white flashing. The bright rings that flash with the bass and the light at the end that flares with the treble will be toned right down.
- The beat will show more gently instead: a slight speed surge, a soft warm glow and subtle colour shifts, all eased in and out rather than snapping.

### 3. Tunnel: realistic rock
- Replace the current pattern with a proper rocky surface: layered, ridged noise for cracks and boulders, with fake lighting (bumps catch the light, crevices go dark).
- Earthy stone colours (greys, browns and ochres) with only subtle colour tinting from the music, instead of rainbow colours.

### 4. Tunnel: turns
- The tunnel will curve left, right, up and down as you fly through it, so you see the passage bend away ahead and the view swings round the corners, like Monkey.
- Gentle, flowing bends with no sudden jerks.

### 5. Tunnel: fog
- Distance fog like Monkey: the tunnel fades into a coloured mist further ahead, so you can't see right to the end.
- The fog colour drifts slowly over time and can shift gently with the music.

### 6. WindowSwap tile
- A new **WindowSwap** tile on the home screen (next to Radio and Visualiser) that opens https://www.window-swap.com/ full screen inside the app: no browser bars, no mouse cursor.
- Remote:
  - **OK or ▶:** open a new window (the app presses the site's own "new window" button).
  - **Back:** return to the home screen.
- Background MP3 music pauses while it's open, so you hear the window's own sounds. The projector stays awake while it's showing.
- Optional **auto-swap** to a new window every few minutes (Off / 2 / 5 / 10 / 15 min), set in Launcher settings.
- Caveats:
  - The remote shortcut relies on the site's current layout. If WindowSwap redesigns its page, watching still works but the shortcut may need an update.
  - It relies on the projector's built-in web engine (Android System WebView) to play the videos. If that struggles, the fallback is a tile that opens the site in TVBro.

### 7. WindowSwap as a screensaver option
- New **Screensaver style** setting:
  - **Pictures & clock:** the current behaviour.
  - **WindowSwap:** after the idle time, the home screen fades into a full-screen WindowSwap window, with a small clock in the corner, and swaps to a new window every few minutes.
- Any button returns to the home screen, as now.
- Background music keeps playing during the screensaver, with the window's sound muted, so your music isn't drowned out.
- If there's no internet, or the page fails to load, it falls back to the normal pictures screensaver.

### 1.3.1 fix (built)
- WindowSwap now opens https://www.window-swap.com/Window directly, and a new window means reloading that page (found by Bimmy). Videos start by themselves.

## v1.4 (built)

### 1. WindowSwap tile: sound on
- Problem: in the WindowSwap tile, windows start muted and there's no way to unmute them with the remote.
- Likely cause: the site starts its videos muted on purpose, because browsers only allow silent videos to autoplay, and expects a click on its own sound button.
- Plan:
  - In the tile (not the screensaver), the app unmutes the video automatically once it starts, and again after every new window.
  - A remote control for sound: **▲ / ▼ or Play/Pause toggles mute**, with a small 🔊 / 🔇 indicator.
  - The app remembers your choice, so if you prefer windows muted, they stay muted.
- The WindowSwap screensaver stays muted as now, so your background music isn't drowned out.

### 2. Magazines tile: our own archive.org magazine reader
- A new **Magazines** tile on the home screen.
- Uses archive.org's free, open services to fetch each issue's scanned pages directly (no web page wrapping). Example issue: https://archive.org/details/tv-times-dec-06-jan-07

**Library screen**
- A grid of cover thumbnails (from archive.org) for every saved magazine, with title and date.
- Shows "continue from page X" on issues you've started.
- Hold OK on a cover: remove from library, or start from the beginning.

**Adding magazines (both ways)**
- **Paste a link:** a new **Magazines** tab on the Wi-Fi upload page. Paste any archive.org link (e.g. `archive.org/details/...`, including links with `/page/...`), and it appears in the library straight away.
- **Search:** a search box in the Magazines tile (e.g. "TV Times 1986"). It searches archive.org's texts and magazines, shows results with covers, and OK adds one to the library.

**Reader**
- **Two-page spread** like a real open magazine, which suits the wide projector screen. The cover and back page show on their own, like a real magazine.
- **Page-curl flip animation** when turning pages.
- Remote:
  - **◀ ▶:** turn pages.
  - **OK:** zoom in on a page. ▲▼◀▶ pan around while zoomed; OK or Back zooms out.
  - **▲ ▼ (not zoomed):** jump 10 pages back or forward.
  - **Back:** return to the library.
- Loads the next few pages ahead in the background, so flips are instant. Shows a soft loading placeholder if a page isn't ready yet.
- Remembers your page in each magazine.
- Optional **auto page turn** every 10, 20, 30 or 60 seconds, for leaving a magazine flicking through on the wall.
- Page count indicator, e.g. "12–13 / 84", fading after a few seconds.
- Background music keeps playing while reading.

**Notes**
- Needs the internet. Pages are cached on the projector as you read, so going back is instant.
- Only shows items that archive.org makes publicly viewable. Borrow-only items will show a friendly "not available to view" message.

## v1.5 (built)

### Bold full-tile banners
- Radio, Visualiser, WindowSwap, Magazines, Retro Games and Search tiles redrawn as bright, edge-to-edge banners with large drawn icons and bold titles (like TV Bro and Kodi).

### Retro Games (first two machines)
- **Retro Games** tile → section with **ZX Spectrum 128K** and **Commodore 16 / Plus/4** tiles, plus **Setup & tips**.
- 3D cassette-case picker per machine: glossy floor reflections, spines, ◀▶ glide, ▲▼ jump 5, OK plays.
- Cover art: your own picture with the same name as the game, then libretro's free box art / title screens, then a generated inlay in the machine's style.
- Launches straight into RetroArch (any edition, including ra32) with Fuse or VICE xplus4. The machine (48K/128K) is chosen automatically by the game file.
- Games tab on the Wi-Fi page: pick the machine, upload game files and optional covers. Stored in Download/ProjectorHome/Games so RetroArch can read them.
- Low-lag tips in Setup & tips. RetroArch's own settings can't be changed from outside on newer Android, so Run-Ahead is a one-time switch in RetroArch.


### 1. WindowSwap sound: still muted (carried over from v1.4). Fixed in v1.5 ✓
- In v1.4, windows still play silently even with sound switched on.
- Most likely cause: the window video plays inside an embedded player from another site (e.g. YouTube or Vimeo) within the page. For security, the app's script can't reach inside it, so the unmute never arrives, and the embedded player has been told to start muted.
- Plan, in order:
  1. Inspect the page in the projector's web view and report what's actually playing (direct video or embedded player, and from where).
  2. If it's an embedded player: rewrite its address to start with sound, or send it the player's own "unmute" command.
  3. Otherwise: find the site's own sound button and press it with a genuine simulated tap, which sites can't tell apart from a real finger.

## v1.6 (built)

### Retro Games: Mega Drive and SNES
- Two new machine tiles in the Retro Games section, next to the Spectrum and C16:
  - **Sega Mega Drive**: emulator Genesis Plus GX (core file `genesis_plus_gx_libretro_android.so`).
  - **SNES**: emulator Snes9x (core file `snes9x_libretro_android.so`).
- **3D picker with the right box for each machine:**
  - Mega Drive: tall black plastic clamshell cases with the cover art (UK/PAL style).
  - SNES: **UK/PAL-style wide cardboard boxes**.
  - Themed backdrops: Mega Drive black and red, SNES grey and purple.
- **Box art** from libretro's free collections ("Sega - Mega Drive - Genesis", "Nintendo - Super Nintendo Entertainment System"), which have very good coverage for these machines. Your own uploaded covers still take priority; otherwise a generated box in the machine's style.
- **Game files:**
  - Mega Drive: .md, .bin, .gen, .smd, .zip
  - SNES: .sfc, .smc, .zip
- **Wi-Fi page Games tab:** Mega Drive and SNES added to the machine list.
- **Setup & tips** updated: in RetroArch, Online Updater → Core Downloader → "Sega - MS/GG/MD/CD (Genesis Plus GX)" and "Nintendo - SNES / SFC (Snes9x - Current)".
- **Gamepad:** a USB or 2.4GHz pad is recommended for these two. Tips on mapping it in RetroArch go in Setup & tips.
- **Lag:** Run-Ahead (1 frame) is especially worthwhile for these two. The guide will point to it.

### Box art for Spectrum and C16 (fix)
- **Problem:** Spectrum and C16 games show generated inlays instead of real covers.
- **Likely causes:**
  1. libretro's collection only matches *exact* names (e.g. "Manic Miner (1983)(Bug-Byte)"). Downloaded game files are usually named differently, so nothing matches.
  2. libretro's Spectrum and Plus/4 collections are much thinner than its console ones.
  3. After a miss, the app waits 7 days before trying again.
- **Plan:**
  - **Spectrum:** look games up by title in **ZXInfo**, the free open API for the ZXDB / Spectrum Computing database. It has scanned cassette inlays and loading screens for most Spectrum releases. Use the front inlay, else the loading screen.
  - **Smarter matching for libretro (all machines):** fetch the collection's list of names once, then match loosely: ignore case, punctuation, underscores and the bracketed year/publisher tags, and take the closest title.
  - **C16 / Plus/4:** libretro has no Plus/4 collection online, so C16 games get a much nicer generated inlay, or your own via Choose cover / the Wi-Fi page.
  - **Choose a cover:** hold OK on a game for "Choose cover…". It shows the candidates found (inlay, loading screen, title screen) for you to pick, or "Use my own" (upload on the Wi-Fi page).
  - **Fresh start:** this update clears the old "no art found" memory so every game is looked up again.
  - Your own uploaded covers still always win.

### Machine artwork on the emulator backgrounds
- Each machine's game-picker backdrop gets a large, stylised illustration of the machine, drawn by the app:
  - **ZX Spectrum 128K:** the black wedge with its keyboard and the rainbow flash.
  - **Commodore 16 / Plus/4:** the dark charcoal case and keyboard.
  - **Mega Drive:** the black console with its controller.
  - **SNES:** the grey console with its controller.
- Set softly into the background (dimmed, slightly out of focus) so the cases stay the star. Stylised drawings without brand logos.
- The Retro Games section screen gets a matching collage of all the machines.

## v1.7 (built)

### Covers
- **Spectrum:** unfolded inlay scans (back + spine + front) are cropped, so the case shows the front panel and the case's side shows the inlay's real spine.
- **Mega Drive / SNES / Amiga:** covers now come from libretro's collection on GitHub (more reliable), with the exact filename tried first, looser matching, and old "(U)/(E) [!]" style names understood.
- **Choose cover:** if nothing is found, it now says why (e.g. couldn't reach the collection).

### Commodore Amiga
- New **Amiga** tile in Retro Games (emulator: PUAE). Big-box cardboard cases, Amiga 500 artwork, floppy-disk banner.
- Games: .adf, .adz, .dms, .ipf, .lha (WHDLoad), .hdf, .m3u, .zip.
- **Kickstart:** upload on the Wi-Fi page (Games → Commodore Amiga). Recognised by checksum and renamed (kick34005.A500, kick40068.A1200, etc.) into Download/ProjectorHome/BIOS. Amiga Forever rom.key supported.
- One-time RetroArch step: Settings → Directory → System/BIOS → Download/ProjectorHome/BIOS.

### Fixes
- Setup & tips: core names corrected ("Snes9x", not "Snes9x - Current"), Amiga steps added.

## v1.8 (built)

### Amiga removed
- Too slow on the projector (PUAE and PUAE 2021 both stuttered), so the Amiga tile, Kickstart handling and upload option are gone. Files already uploaded stay in Download/ProjectorHome.

### Arcade added
- New **Arcade** tile (emulator: FinalBurn Neo). Games are zips from a FinalBurn Neo romset (pacman.zip, sf2.zip…), not renamed or unzipped.
- Short names become full titles ("sf2" becomes "Street Fighter II: The World Warrior") using libretro's FinalBurn Neo list, downloaded once.
- Games stand on the shelf as their original **arcade flyers**, with title screens and in-game shots as other choices. Neon purple shelf with arcade cabinets.
- neogeo.zip (Neo Geo BIOS) is uploaded with the games and hidden from the shelf. The Wi-Fi page says whether it's there.
- Hold OK on a game: choose a cover, or switch that game to **MAME 2003-Plus** (remembered per game).

## v1.9 (built)

### HDMI tile
- New **HDMI** tile on the home screen (the maker's HDMI app hides itself from app lists).
- Tries Android TV's own input switching first, then the maker's HDMI app opened directly. Whatever works is remembered.
- Hold OK (or Menu) on the tile: choose the way yourself, forget the choice, or see "What the projector reports" (send that to Claude if HDMI won't open).
- Lag: the HDMI picture goes through the projector's video chip whichever app opens it, so the fix is in the projector's picture settings (keystone 0, MEMC off, noise reduction off, game mode on).

## v1.10 (built)

### SEALOOK for Cats tile
- New tile that plays the SEALOOK for Cats 24/7 YouTube live stream full screen in our own window (no YouTube or SmartTube app), with sound on.
- Uses YouTube's own embedded player with no controls or extras on screen. If YouTube ever refuses the embed, it falls back to the YouTube mobile page with everything but the video hidden.
- OK reloads the stream. BACK goes home.
- Hold OK (or Menu) on the tile to change the link, in case the stream restarts with a new one ("Original link" puts it back).

### Radio visualiser: Starfield
- New fifth mode: fly through 900 stars on the graphics chip. Bass surges the speed and stretches the stars into streaks, mid slowly turns the view, treble makes stars sparkle and brings out colour.

## Ideas for later

### Possible later update: Decca Colour tile (planned, not scheduled)
- A **Decca Colour** tile that opens Bimmy's retro TV site full screen inside the app (no browser bars):
  https://decca-colour-1980s-british-telly.timfr33m4n.workers.dev/classic
- **All done in the launcher** (option 1), with no changes to the site itself:
  - Zooms the page out so the whole TV set is visible on the projector.
  - Presses "Tap the screen to start" automatically, so the set comes on with sound.
  - Injected code makes the programme guide (EPG) a floating overlay and makes it work with the remote.
- **Remote:**
  - ▲▼: change channel (the site's own keys).
  - 1–4: jump to a channel (if the remote has number keys).
  - **Guide key:** Menu, or a long press of OK (both will work). Opens the floating EPG.
  - In the guide: ◀▶▲▼ move a highlight between programmes, OK plays the chosen programme, Back closes the guide.
  - Back (guide closed): return to the home screen.
- Background music pauses while it's open, and the projector stays awake.
- **Caveat:** because it works on the page from outside, a future redesign of the site could need the launcher code updating.


### Possible later update: more Retro Games machines (Mega Drive, SNES; N64 depends on the projector's chip). Original plan below
- **Separate tile for each machine:** ZX Spectrum 128K, Commodore 16, Mega Drive, SNES. (N64 left out for now; it depends on the projector's chip.)
- **Emulators:** RetroArch (free, open source), with Fuse (Spectrum 128K), VICE xplus4 (C16), Genesis Plus GX (Mega Drive) and Snes9x (SNES). One-time setup: install RetroArch and download these four emulators from its Online Updater (step-by-step guide to be written).
- **3D box game picker for each machine:**
  - The selected box faces forward; neighbours fan out to the sides showing their spines, with a reflection on a glossy floor. ◀▶ glides along the shelf.
  - Real box shapes: cassette cases (Spectrum, C16), tall clamshell cases (Mega Drive), **UK/PAL-style** wide cardboard boxes (SNES).
  - Themed backdrop per machine (Spectrum rainbow stripes, C16 grey/silver, Mega Drive black/red, SNES grey/purple).
  - Details panel: title, year, publisher, last played. OK launches straight into the game, without RetroArch's menus.
  - Drawn on the graphics chip like the tunnel.
- **Box art:** libretro's free thumbnail collection (matched by filename), Spectrum loading screens as a fallback, your own art uploaded on the Wi-Fi page with the same name as the game, or a neat generated box in the machine's style.
- **Adding games:** a new Games tab on the Wi-Fi upload page. Files sort themselves by machine (.tap/.tzx/.z80, .prg/.d64, .md/.bin/.gen, .sfc/.smc).
- **Recently played** row.
- **Low input lag built in:** the launcher passes RetroArch low-lag settings for each machine (run-ahead for Mega Drive and SNES, smaller buffers and frame delay), with a "Low-lag mode" on/off switch in Launcher settings.
- **Tips to include in the guide:**
  - Keystone correction to 0, motion smoothing / MEMC off, picture enhancements off, game mode on if available.
  - Prefer a wired USB or 2.4GHz-dongle gamepad over Bluetooth.
  - Test with the free 240p Test Suite.

- Sleep timer
- Now-playing music tile with fade-in/out
- Custom pictures for apps without a banner
- Quick toggles (Wi-Fi, Bluetooth, volume)
- Kids / guest mode with PIN
