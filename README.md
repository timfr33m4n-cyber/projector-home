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

The easiest way to add pictures and music is a USB stick with two folders, for example `Wallpapers` and `Music`. Plug it in, open **Launcher settings** (the tile at the end of the Favourites row), and pick each folder with the remote.

- **Favourites:** hold OK on any app (or press the Menu button) to add, move, hide or get info on it.
- **Back** jumps to the top. **Play/Pause** and **Next** on the remote control the music while you're on the home screen.
- Music pauses automatically when you open an app.
