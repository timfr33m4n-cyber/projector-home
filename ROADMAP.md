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

## Ideas for later
- Sleep timer
- Internet radio
- Now-playing music tile with fade-in/out
- Custom pictures for apps without a banner
- Quick toggles (Wi-Fi, Bluetooth, volume)
- Kids / guest mode with PIN
