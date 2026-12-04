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

## Ideas for later
- Sleep timer
- Now-playing music tile with fade-in/out
- Custom pictures for apps without a banner
- Quick toggles (Wi-Fi, Bluetooth, volume)
- Kids / guest mode with PIN
