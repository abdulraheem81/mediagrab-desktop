# MediaGrab Desktop (Windows · macOS · Linux)

The desktop version of MediaGrab. Same idea, same UI and the same yt-dlp engine as the Android
app: paste a link, pick **MP4** (Best / 1080p / 720p / 480p / 360p) or **MP3**, download.

Built with **Compose Multiplatform for Desktop**, so the UI code is the Android Compose screen
with the phone-only parts swapped out.

## Run it on your computer

You need a **JDK 17 or newer** (the one the Android project already uses works).

```bash
cd desktop
./gradlew run          # macOS / Linux
gradlew.bat run        # Windows
```

If Gradle can't find Java on your Mac, uncomment the `org.gradle.java.home` line in
`desktop/gradle.properties`.

**First launch** downloads the engine into the app's data folder (one time only, about
60–120 MB depending on the OS): the official yt-dlp executable, ffmpeg + ffprobe and Deno (the
JavaScript runtime yt-dlp needs for YouTube). If ffmpeg or Deno are already installed
(Homebrew, apt, winget…), those are used instead and not downloaded.

## Build installers

| OS | Command (run on that OS) | Output in `build/compose/binaries/main/` |
| --- | --- | --- |
| macOS | `./gradlew packageDmg` | `dmg/MediaGrab-1.0.0.dmg` |
| Windows | `gradlew.bat packageMsi` (or `packageExe`) | `msi/MediaGrab-1.0.0.msi` |
| Linux | `./gradlew packageDeb` (or `packageRpm`) | `deb/mediagrab_1.0.0_amd64.deb` |

Each installer includes its own trimmed Java runtime, so users don't need Java installed.

Java's packager can only build an installer for the OS it runs on. To get **all three from
your Mac**, move `desktop/ci/desktop.yml` to `.github/workflows/desktop.yml` at the top of
the project, push it to GitHub and run the **Desktop builds** workflow (Actions tab → Run workflow). It builds the .dmg (Apple
Silicon and Intel), .msi and .deb and attaches them as downloadable artifacts. It also runs
automatically when you push a tag like `v1.0.0`.

Windows needs the WiX Toolset for `packageMsi`; Compose downloads it automatically.

## Where things go

| | Windows | macOS | Linux |
| --- | --- | --- | --- |
| Videos | `Videos\MediaGrab` | `Movies/MediaGrab` | `~/Videos/MediaGrab` |
| Music | `Music\MediaGrab` | `Music/MediaGrab` | `~/Music/MediaGrab` |
| Engine + history | `%LOCALAPPDATA%\MediaGrab` | `~/Library/Application Support/MediaGrab` | `~/.local/share/mediagrab` |

⋮ menu → **Change download folder…** puts both MP4s and MP3s in one folder of your choice.

## What changed from the Android app

| Android | Desktop |
| --- | --- |
| `youtubedl-android` (bundled Python + QuickJS) | Official standalone yt-dlp + Deno, fetched per OS on first run ([Engine.kt](src/main/kotlin/com/transcode/app/engine/Engine.kt)) |
| WorkManager background jobs | Coroutines, 3 downloads at a time ([DownloadManager.kt](src/main/kotlin/com/transcode/app/engine/DownloadManager.kt)) |
| MediaStore (Movies/Music) | Plain files in Videos/Music ([Platform.kt](src/main/kotlin/com/transcode/app/Platform.kt)) |
| Share → MediaGrab | Copy a link, switch to the app: it's pasted in automatically. Enter starts the download. |
| Tap to play / Share | Open, and Show in Finder / Explorer / file manager |
| Notifications | In-app messages; quitting with downloads running asks first |
| Coil thumbnails | Small built-in loader ([Thumbnails.kt](src/main/kotlin/com/transcode/app/ui/Thumbnails.kt)) |
| AdMob banner + interstitial | **Removed.** AdMob only exists for Android and iOS. |

The engine's self-update (⋮ → **Update download engine**, plus an automatic check every 3 days)
works the same way. Use it first whenever a site stops working.

## Notes

- **macOS "unidentified developer":** the .dmg isn't signed, so the first time, right-click the
  app → Open. To ship it to other people properly you need an Apple Developer ID and
  notarization (`macOS { signing { … }; notarization { … } }` in `build.gradle.kts`).
- **Windows SmartScreen** may warn about the unsigned installer for the same reason. Click
  "More info" → "Run anyway", or sign it with a code-signing certificate.
- **Licence:** yt-dlp is Unlicense, ffmpeg (these builds) and the original Android engine are
  GPL. If you distribute the app, ship it under GPL-3.0 and offer the source.
- Only download content you own or have permission to save, and respect each site's terms.
