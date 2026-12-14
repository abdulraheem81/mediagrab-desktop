# MediaGrab

An Android app that saves video and audio from YouTube, Facebook, Instagram, TikTok, X and
roughly 1,800 other sites. Paste a link (or share one into the app) and pick **MP4** or **MP3**.

## What's inside

It bundles the real [yt-dlp](https://github.com/yt-dlp/yt-dlp) engine — Python, ffmpeg and a
QuickJS JavaScript runtime — and runs it on the phone. Nothing is sent to a conversion server,
so there is no third-party service in the middle and no upload of your links.

- **Engine:** [`deniscerri/youtubedl-android` 0.19.0](https://github.com/deniscerri/youtubedl-android).
  This fork is used instead of the better-known `JunkFood02` one because yt-dlp now requires an
  external JavaScript runtime to extract YouTube, and this fork bundles QuickJS (`libqjs.so`)
  and wires it up automatically.
- **UI:** Jetpack Compose, Material 3 (follows your wallpaper colours on Android 12+).
- **Downloads:** WorkManager foreground jobs, so they keep running when the app is in the
  background and survive the screen locking.
- **Storage:** finished files go to `Movies/MediaGrab` or `Music/MediaGrab` through MediaStore,
  which means **no storage permission is requested at all**. They show up in your gallery and
  music player automatically.

## Features

- Paste a link, or use **Share → MediaGrab** from any app.
- MP4 (Best / 1080p / 720p / 480p / 360p) or MP3 (highest-quality audio, with cover art and tags).
- Title, channel and thumbnail preview before you download.
- Live progress with percentage and ETA, plus a cancel button in the notification.
- Retry on failure, with plain-language error messages.
- History list; tap to play, or share the saved file.
- **Update download engine** in the ⋮ menu — pulls the latest yt-dlp. Use this first whenever a
  site stops working, since sites change constantly.

## Building

Requires the Android SDK and a JDK 17. Both are already configured in `gradle.properties`
and `local.properties` for this machine.

```bash
./gradlew assembleDebug
```

APKs land in `app/build/outputs/apk/debug/`. They're split per CPU architecture:

| File | Use for |
| --- | --- |
| `app-arm64-v8a-debug.apk` | **Almost every modern phone** — install this one |
| `app-armeabi-v7a-debug.apk` | Old 32-bit phones |
| `app-x86_64-debug.apk` | Emulators |
| `app-universal-debug.apk` | All of the above in one 252 MB file |

Each split is about 110 MB because Python and ffmpeg are bundled inside.

Install to a connected phone:

```bash
~/Library/Android/sdk/platform-tools/adb install -r app/build/outputs/apk/debug/app-arm64-v8a-debug.apk
```

To install on a phone without a cable, copy the `arm64-v8a` APK across and open it; Android will
ask you to allow installing from unknown sources.

## Ads (AdMob)

- **Banner** pinned to the bottom of the screen (anchored adaptive).
- **Interstitial** after a download finishes. It's paced so it never shows on the first download
  and at most once every 3 minutes, and it never holds up the download itself.
- **Consent:** Google's UMP SDK shows the GDPR consent form to EEA/UK users before any ad
  loads, and adds "Privacy & ad settings" to the ⋮ menu where it's required.

| Build | App ID | Ad units |
| --- | --- | --- |
| Debug | Google's test ID | Google's test units (safe to tap) |
| Release | `releaseAdmobAppId` in [app/build.gradle.kts](app/build.gradle.kts) | Live units in [AdIds.kt](app/src/main/java/com/transcode/app/ads/AdIds.kt) |

The release build checks the app ID's format and refuses to build if it's wrong, because the
ads SDK crashes the app at launch on a malformed ID. Don't tap your own live ads — AdMob treats
that as invalid traffic and can suspend the account.

## Release build

`assembleRelease` is signed with the debug key so it installs without extra setup. Before
distributing it anywhere, replace that with a real keystore in `app/build.gradle.kts`.

## Code map

| File | Role |
| --- | --- |
| [Engine.kt](app/src/main/java/com/transcode/app/engine/Engine.kt) | Unpacks python/ffmpeg once, handles yt-dlp self-update |
| [Downloader.kt](app/src/main/java/com/transcode/app/engine/Downloader.kt) | Builds the yt-dlp command for MP4/MP3 and runs it |
| [MediaSaver.kt](app/src/main/java/com/transcode/app/engine/MediaSaver.kt) | Publishes the finished file to Movies/Music via MediaStore |
| [DownloadWorker.kt](app/src/main/java/com/transcode/app/engine/DownloadWorker.kt) | Background job, notifications, error translation |
| [DownloadStore.kt](app/src/main/java/com/transcode/app/engine/DownloadStore.kt) | Download list, persisted as JSON |
| [MainScreen.kt](app/src/main/java/com/transcode/app/ui/MainScreen.kt) | The whole UI |

## Notes and limits

- **Playlists are off.** Each download is a single video (`--no-playlist`).
- **Logins aren't supported.** Private or follower-only posts, age-restricted videos and
  members-only content will fail, because the app has no way to pass your cookies to yt-dlp.
- **YouTube occasionally pushes back** with "Sign in to confirm you're not a bot". Updating the
  engine usually clears it; otherwise wait a while.
- **First launch takes a few seconds** while Python and ffmpeg are unpacked, and the app updates
  yt-dlp straight away (the copy bundled in the library is too old for YouTube). After that it
  re-checks for a new yt-dlp every 3 days.

## Licence

The bundled engine is **GPL-3.0**. That's fine for your own use, but if you ever distribute this
app, the whole app has to be GPL-3.0 and you must offer the source. Also: only download content
you own or have permission to save, and respect each site's terms of service.
