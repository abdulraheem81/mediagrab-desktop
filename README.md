<p align="center">
  <img src="desktop/icons/icon.png" width="112" alt="MediaGrab icon">
</p>

<h1 align="center">MediaGrab</h1>

<p align="center">
  Save video and audio from YouTube, Facebook, Instagram, TikTok, X and about 1,800 other sites<br>
  as <b>MP4</b> or <b>MP3</b>, on <b>Windows</b>, <b>macOS</b>, <b>Linux</b> and <b>Android</b>.
</p>

<p align="center">
  <a href="https://github.com/abdulraheem81/mediagrab-desktop/releases/latest"><b>⬇ Download the latest version</b></a>
</p>

---

## Features

- **MP4 video** in Best, 1080p, 720p, 480p or 360p
- **MP3 audio** at the highest quality, with cover art, title and artist tags
- **Preview first:** see the title, channel and thumbnail before you download
- **Copy and go:** copy a link in your browser, switch to MediaGrab, and it's already pasted in (on Android, use **Share → MediaGrab** from any app)
- **Several at once:** up to 3 downloads run side by side, with progress, time left, cancel and retry
- **Download history:** open a finished file or show it in its folder with one click
- **Stays working:** a built-in updater keeps the download engine current as sites change
- **Private:** everything runs on your device; your links aren't sent to any conversion website
- **Free and open source:** no ads, no tracking, GPL-3.0
- **Light and dark mode** follow your system setting

## Download and install

Go to **[Releases](https://github.com/abdulraheem81/mediagrab-desktop/releases/latest)** and pick the file for your device:

| Your device | File |
| --- | --- |
| Mac with **Apple Silicon** (M1, M2, M3, M4…) | `MediaGrab-macOS-AppleSilicon.dmg` |
| Mac with **Intel** | `MediaGrab-macOS-Intel.dmg` |
| **Windows** 10 / 11 | `MediaGrab-Windows.msi` |
| **Linux** (Ubuntu, Debian, Mint, Pop!_OS…) | `MediaGrab-Linux.deb` |
| **Android** phone, Android 10 or newer (almost every phone) | `MediaGrab-Android-arm64.apk` |
| Older 32-bit Android phone | `MediaGrab-Android-armv7.apk` |
| Not sure which Android file | `MediaGrab-Android-universal.apk` (bigger, works on all) |

Not sure which Mac you have? Open the Apple menu  → **About This Mac**. "Chip: Apple M…" means Apple Silicon; "Processor: Intel" means Intel.

### macOS

1. Open the `.dmg` and drag **MediaGrab** into **Applications**.
2. The first time, **right-click MediaGrab → Open**, then click **Open** again.
   macOS asks because the app isn't signed with an Apple developer certificate yet. After that it opens normally.

### Windows

1. Double-click `MediaGrab-Windows.msi` and follow the installer. No admin rights needed.
2. If **Windows protected your PC** appears, click **More info → Run anyway**.
3. Start MediaGrab from the Start menu.

### Linux

```bash
sudo apt install ./MediaGrab-Linux.deb
```

Then start **MediaGrab** from your app menu, or run `/opt/mediagrab/bin/MediaGrab`.

### Android

1. Download the APK on your phone and open it.
2. When Android asks, allow **Install unknown apps** for your browser or file manager, then tap **Install**.
3. To download from YouTube, TikTok and other apps, tap **Share → MediaGrab**.

Saved videos appear in your gallery (`Movies/MediaGrab`) and songs in your music player (`Music/MediaGrab`).
**F-Droid:** MediaGrab is being submitted to [F-Droid](https://f-droid.org), so you'll be able to install and update it from there.
If you installed v1.0.0, uninstall it first: from v1.0.1 the app has a new ID (`io.github.abdulraheem81.mediagrab`).

## How to use

1. **Copy** a video link (for example from YouTube's Share button or your browser's address bar).
2. **Switch to MediaGrab.** The link is pasted in automatically. You can also paste it yourself.
3. Choose **Video (MP4)** with a quality, or **Audio (MP3)**.
4. Click **Download MP4 / MP3**, or press **Enter**.
5. When it's done, click ▶ to play it, or the folder icon to see it in Finder / Explorer.

**The first launch** sets up the download engine (about a minute, one time only). You'll see the progress at the top of the window.

## Where your files go

| | Windows | macOS | Linux | Android |
| --- | --- | --- | --- | --- |
| Videos (MP4) | `Videos\MediaGrab` | `Movies/MediaGrab` | `~/Videos/MediaGrab` | `Movies/MediaGrab` |
| Music (MP3) | `Music\MediaGrab` | `Music/MediaGrab` | `~/Music/MediaGrab` | `Music/MediaGrab` |

On desktop, to save somewhere else, open the **⋮** menu → **Change download folder…**

## Troubleshooting

| Problem | What to do |
| --- | --- |
| A site stopped working | **⋮ → Update download engine**, then try again. Sites change often; this fixes most problems. |
| "YouTube asked to confirm you're not a bot" | Update the engine, or wait a while and try again. |
| "That quality isn't available" | Pick **Best**. |
| "This video needs a login" | Private, members-only and age-restricted videos aren't supported. |
| Setup failed on first launch | Check your internet connection and click **Retry** in the red banner. |
| Mac says the app "can't be opened" | Right-click the app → **Open** (see install steps above). |
| Android says "App not installed" | Uninstall the old MediaGrab first, then install the new APK. Builds from GitHub and F-Droid are signed differently, so you can't update one with the other. |

## Under the hood

MediaGrab is built with Kotlin: Compose Multiplatform on desktop ([desktop/](desktop)) and Jetpack Compose on Android ([android/](android)). It uses
[yt-dlp](https://github.com/yt-dlp/yt-dlp) for downloading, [ffmpeg](https://ffmpeg.org) for
converting, and [Deno](https://deno.com) to handle YouTube. These are fetched for your system
on first launch and kept in the app's data folder.

### Build from source

Requires JDK 17 or newer.

```bash
cd desktop
./gradlew run            # run the app
./gradlew packageDmg     # macOS installer   (on a Mac)
./gradlew packageMsi     # Windows installer (on Windows)
./gradlew packageDeb     # Linux installer   (on Linux)

cd android
./gradlew assembleRelease   # Android APKs (needs the Android SDK)
```

Pushing a tag such as `v1.0.1` makes GitHub Actions build all the installers and APKs and publish a new release.
Developer notes are in [desktop/README.md](desktop/README.md).

## Licence and fair use

MediaGrab is free software under the [GPL-3.0](LICENSE). Only download content you own or have permission to save,
and respect each site's terms of service.
