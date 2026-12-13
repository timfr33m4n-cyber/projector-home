# Projector Home

A simple home screen for Android TV projectors. It shows your apps as big tiles, plays a slideshow of your pictures in the background, and can play music from a folder.

## 1. Put it on GitHub (GitHub builds the app for you)

1. On github.com, click **+ → New repository**. Name it `projector-home` and choose **Public**, so the projector can download the app without signing in. Tick nothing else, then click **Create repository**.
2. On the new repository page, click **uploading an existing file**.
3. On your Chromebook, extract the zip. Open the `ProjectorHome` folder in the Files app.
4. **Show hidden files:** click the ⋮ menu (top right of Files) and choose **Show hidden files**. You must see a folder called `.github`, because that folder tells GitHub how to build the app.
5. Select **everything inside** `ProjectorHome` (Ctrl+A), including `.github`, and drag it onto the GitHub upload page. Then click **Commit changes**.
6. Click the **Actions** tab. A build starts by itself and takes about 3–5 minutes. A green tick means it worked. A red cross means it didn't: open it, copy the error, and send it to Claude.

**If `.github` won't upload:** on the repository page, click **Add file → Create new file**. Type `.github/workflows/build.yml` as the name, paste in the contents of that file, and commit it.

## 2. Install it on the projector

Every successful build is published under **Releases**. In TVBro on the projector, go to:

```
https://github.com/YOUR-USERNAME/projector-home/releases/latest/download/ProjectorHome.apk
```

Install the APK the same way you installed SmartTube. To update later, upload the changed files to GitHub, wait for the green tick, and download from the same address again. It installs over the old version and keeps your settings.

## 3. Make it your home screen

Open **Projector Home** from the projector's app list, then press the **Home** button. If you're asked which app to use, choose **Projector Home → Always**.

If Home still goes to the old screen, you'll need a one-time command from your Chromebook:

1. On the projector, go to **Settings → Device Preferences → About** and select **Build** 7 times. Then, in **Developer options**, turn on **USB debugging** (also called network or ADB debugging).
2. On the Chromebook, turn on **Linux** (Settings → Advanced → Developers). In the Linux terminal, run:
   ```
   sudo apt install adb
   adb connect PROJECTOR-IP:5555
   adb shell cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME
   ```
   You can find the projector's IP address under Settings → Network. The last line prints the current home app, for example `com.something.launcher/...`.
3. Turn that app off (replace the name with yours):
   ```
   adb shell pm disable-user --user 0 com.something.launcher
   ```
   **To undo it:** `adb shell pm enable com.something.launcher`

## 4. Pictures and music

**Wi-Fi transfer (easiest):** open Launcher settings, look under *Wi-Fi transfer* for the upload address (something like `http://192.168.1.50:8080`), and open it in a browser on your phone or Chromebook. Upload pictures and MP3s there, then set *Picture source* and *Music source* to **Wi-Fi uploads**.

**Bing wallpapers:** set *Picture source* to **Bing daily wallpapers**, and new pictures download by themselves.

**USB stick:**

A USB stick also works: with two folders, for example `Wallpapers` and `Music`. Plug it in, open **Launcher settings** (the tile at the end of the Favourites row), and pick each folder with the remote.

- **Favourites:** hold OK on any app (or press the Menu button) to add, move, hide or get info on it.
- **Back** jumps to the top. **Play/Pause** and **Next** on the remote control the music while you're on the home screen.
- Music pauses automatically when you open an app.
- **Weather:** in Launcher settings → Weather → Location, search for your town.
- **Screensaver:** after a few minutes without button presses, only the pictures, clock and weather stay on screen. Press any button to come back.
- **Tiles:** hold OK on an app and choose *Rename*. Tile size and tiles per row are in Launcher settings.
- **Radio:** open the Radio tile. ▲▼ changes station, ◀▶ changes the visuals, OK pauses, and holding OK opens My stations, where you can search for any station.
- **Visualiser:** the Visualiser tile shows full-screen visuals for your MP3s. ◀▶ changes the style and Back closes it. Allow the Microphone permission when asked so the visuals move with the music (nothing is recorded).
- **WindowSwap:** the WindowSwap tile opens a window somewhere in the world. OK opens a new one and Back returns home. Settings → WindowSwap can swap windows automatically, and Settings → Screensaver style can use WindowSwap as the screensaver (muted, so your music keeps playing).
- **Magazines:** read magazines from archive.org as two-page spreads with page-turn animation. Add them with Search in the Magazines tile, or paste archive.org links on the Wi-Fi page's Magazines tab. ◀▶ turns pages, ▲▼ jumps 10 pages, OK zooms in, and Play/Pause starts or stops the auto page turn.
- **WindowSwap sound:** ▲▼ switches the sound on or off while watching.
- **Retro Games:** install RetroArch and its Spectrum (Fuse) and C16/Plus/4 (VICE xplus4) emulators once (see Setup & tips in the Retro Games tile), then upload games on the Wi-Fi page's Games tab.
- **WindowSwap:** press Menu while watching to see what the page is playing (helps fix sound problems).
- **Covers:** hold OK (or press Menu) on a game in the shelf to choose a different cover from the ones found online, or remove one you chose.
- **Arcade:** upload FinalBurn Neo romset zips (plus neogeo.zip for Neo Geo games) on the Wi-Fi page (Games → Arcade). Hold OK on a game to switch it to MAME 2003-Plus.
- **HDMI:** the HDMI tile switches to the projector's HDMI input. Hold OK on it to choose a different way, or to see what the projector reports.
- **SEALOOK for Cats:** the tile plays the live stream full screen. Hold OK on it to change the link if the stream restarts.
- **Starfield:** the fifth radio visualiser mode (◀ ▶ to switch modes).
