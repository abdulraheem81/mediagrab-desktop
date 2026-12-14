## Download

| Your device | File |
| --- | --- |
| **Mac with Apple Silicon** (M1, M2, M3, M4…) | `MediaGrab-macOS-AppleSilicon.dmg` |
| **Mac with Intel** | `MediaGrab-macOS-Intel.dmg` |
| **Windows 10 / 11** | `MediaGrab-Windows.msi` |
| **Linux** (Ubuntu, Debian, Mint…) | `MediaGrab-Linux.deb` |
| **Android phone** (almost all, Android 10+) | `MediaGrab-Android-arm64.apk` |
| Older 32-bit Android phone | `MediaGrab-Android-armv7.apk` |
| Not sure / emulator | `MediaGrab-Android-universal.apk` (bigger, works everywhere) |

Not sure which Mac you have?  → About This Mac. "Chip: Apple M…" means Apple Silicon.

## New in 1.0.1

- **Android: no more ads.** MediaGrab is now fully free and open source (GPL-3.0), with no Google libraries, ready for F-Droid.
- **Android: new app ID** (`io.github.abdulraheem81.mediagrab`). If you installed 1.0.0, uninstall it first.

## What MediaGrab does

- Save video as **MP4** (Best, 1080p, 720p, 480p, 360p) or audio as **MP3** with cover art and tags
- Works with YouTube, Facebook, Instagram, TikTok, X and about 1,800 other sites
- Copy a link, switch to MediaGrab: it's pasted in automatically (on Android: Share → MediaGrab)
- Preview with title, channel and thumbnail before downloading
- Up to 3 downloads at once, with progress, time left, cancel and retry
- **Update download engine** in the ⋮ menu keeps up with site changes

On desktop, the first launch downloads the download engine (yt-dlp, ffmpeg and Deno) once; that takes a minute.

## First-time open

These installers aren't code-signed yet, so your system will warn you once:

- **Mac:** open the .dmg, drag MediaGrab to Applications, then **right-click → Open → Open**.
- **Windows:** if SmartScreen appears, click **More info → Run anyway**.
- **Linux:** `sudo apt install ./MediaGrab-Linux.deb`
- **Android:** open the APK on your phone and allow "Install unknown apps" for your browser or file manager when asked.

See the [README](https://github.com/abdulraheem81/mediagrab-desktop#readme) for full instructions.
