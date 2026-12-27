<div align="center">

<img src="docs/images/logo.svg" width="112" alt="PlayNKeep logo">

# PlayNKeep

**Ad-free YouTube and YouTube Music for Android, with a video and MP3 downloader built in.**<br>
No ads, no account, no root, no subscription.

[![Latest release](https://img.shields.io/github/v/release/Harsh3493/PlayNKeep?label=release&color=FF5A3D)](https://github.com/Harsh3493/PlayNKeep/releases/latest)
[![CI](https://github.com/Harsh3493/PlayNKeep/actions/workflows/ci.yml/badge.svg)](https://github.com/Harsh3493/PlayNKeep/actions/workflows/ci.yml)
[![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white)](#download)
[![License: GPL-3.0](https://img.shields.io/badge/license-GPL--3.0-blue)](LICENSE)

[Download](#download) · [Features](#features) · [Questions](#questions) · [Build](#build-it-yourself) · [Contribute](CONTRIBUTING.md)

</div>

PlayNKeep, called TubeNest until version 1.24, is a free, open-source YouTube client. Its screens look and work like the YouTube and YouTube Music apps, so there is nothing new to learn. Whatever plays can be saved to the phone, as video in up to 4K or as MP3.

<p align="center">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/1.png" width="24%" alt="Search results in the ad-free YouTube screens">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/2.png" width="24%" alt="Choosing a quality to download a YouTube video or MP3">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/3.png" width="24%" alt="A song playing in the YouTube Music screens">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/4.png" width="24%" alt="PlayNKeep home screen">
</p>
<p align="center">
  <img src="fastlane/metadata/android/en-US/images/tenInchScreenshots/1.png" width="97%" alt="YouTube without ads on an Android tablet">
</p>

<sub>Pictures show <a href="https://studio.blender.org">Blender Studio</a>'s open movies and music by Kevin MacLeod.</sub>

## Features

### Watch YouTube without ads
- Home, search, channels, playlists, comments and descriptions, laid out like the YouTube app
- Swipe down for the small player and keep searching; swipe up or turn the phone for full screen
- Double tap to skip, hold for 2x speed, quality up to what the video offers, captions, sleep timer
- Picture-in-picture over other apps, and background play with the screen off, each with its own switch
- Shorts are hidden, with a switch to bring them back

### Listen to YouTube Music for free
- Song page, queue, lyrics, mixes, artists, albums, charts and moods, laid out like YouTube Music
- Background play, lock screen and headset buttons
- Shuffle, repeat, and similar songs when the queue ends

### Download videos and music
- Videos from 144p to 4K as MP4, with or without sound, and 5.1 sound where there is any
- MP3 with the cover picture, or only a part of a video or song
- Whole playlists, several downloads at once, pause and resume
- Or share a link from any other app to PlayNKeep and pick a quality
- Saved in `Download/PlayNKeep`, or in a folder you choose

### Yours only
- Subscriptions, likes, history and playlists without an account. They stay on the device
- No analytics, no tracking, no server of ours

### On every screen
- Phones, tablets and foldables, upright and turned, in split screen and floating windows
- Downloaded music in Android Auto, and an APK for older car screens
- Light and dark, eight colour themes, larger controls

## Download

Get the APK from the **[latest release](https://github.com/Harsh3493/PlayNKeep/releases/latest)**.

| File | For |
|---|---|
| `PlayNKeep-…-arm64-v8a.apk` | **Most phones and tablets.** Take this one if you aren't sure |
| `PlayNKeep-…-armeabi-v7a.apk` | Old 32-bit phones and many Android car screens |
| `PlayNKeep-…-x86_64.apk` | Emulators and Chromebooks |
| `PlayNKeep-…-universal.apk` | Works everywhere, but is more than twice as large |

Open the file on the phone and allow your browser or file manager to install apps when Android asks. Needs Android 8.0 or newer. Updates install over the old version and keep everything. `SHA256SUMS.txt` has the checksums.

From version 1.26 on, PlayNKeep tells you about new versions and installs them when you tap Update. To look right away, open Settings and tap Check under App update.

## Questions

**Is this a YouTube mod or a YouTube Music mod?**
No. Modded APKs are patched copies of Google's apps. PlayNKeep is an app of its own, with its source here to read, and works beside the original apps. It is an alternative for people who looked for a YouTube mod APK to get rid of ads or to play in the background.

**Do I need to sign in?**
No, and you can't. You can subscribe, like and keep playlists, but only on this device: nothing is synchronised with a Google account, and comments can only be read.

**An ad got through, or a video won't play.**
YouTube changes often. Ad rules renew themselves every day and the downloader every few days, so close the app, open it again, and tap Check under App update in Settings. If it stays, please [report it](https://github.com/Harsh3493/PlayNKeep/issues/new/choose).

**Why isn't it on Google Play?**
Google doesn't allow apps there that block YouTube's ads or download from it.

**How do I see it in Android Auto?**
In the phone's Android Auto settings, tap Version ten times, open Developer settings and turn on Unknown sources. Then turn PlayNKeep on under Customise launcher.

**Can it play on a TV, or in the YouTube app of a car?**
There is no casting. Android Auto gets downloaded music only.

## Build it yourself

You need JDK 17 or newer and the Android SDK, or just Android Studio.

```bash
git clone https://github.com/Harsh3493/PlayNKeep.git
cd PlayNKeep
./gradlew :app:assembleDebug
```

The APK is in `app/build/outputs/apk/debug/`. Tests: `./gradlew :app:testDebugUnitTest`.

| Where | What |
|---|---|
| `app/src/main/java/app/tubenest/core` | Links, names, formats, ad rules. Plain Kotlin |
| `…/watch`, `app/src/main/assets/watch` | YouTube's own page, out of sight, which plays and answers questions |
| `…/tube` | Lists, the queue, suggestions |
| `…/download`, `app/engine` | yt-dlp and ffmpeg, the download queue |
| `…/playback` | Playing downloaded files, Android Auto |
| `…/data` | Downloads, settings, likes, history |
| `…/ui` | Screens: `ui/tube` YouTube, `ui/music` YouTube Music, `ui/player` the video player |
| [`docs/design.md`](docs/design.md) | Why it is built this way |
| [`docs/releasing.md`](docs/releasing.md) | Making a release |

Built with Kotlin, Jetpack Compose, Material 3, Media3, Room, Coil and coroutines.

## Contributing

Bug reports and pull requests are welcome, see [CONTRIBUTING.md](CONTRIBUTING.md). Changes are listed in [CHANGELOG.md](CHANGELOG.md), security problems go [here](SECURITY.md).

## Thanks

- [yt-dlp](https://github.com/yt-dlp/yt-dlp) and [FFmpeg](https://ffmpeg.org), which do the downloading and converting
- [youtubedl-android](https://github.com/yausername/youtubedl-android), which brings them to Android
- [uBlock Origin](https://github.com/uBlockOrigin/uAssets), whose filter lists say what an ad is
- [Manrope](https://github.com/sharanda/manrope), the typeface

## Legal

PlayNKeep is not affiliated with, endorsed by or connected to YouTube or Google. YouTube and YouTube Music are trademarks of Google LLC. Blocking ads and downloading can be against [YouTube's terms](https://www.youtube.com/t/terms), and copyright law applies to what you save. Download only what you may, and support the people whose work you enjoy.

## License

[GPL-3.0](LICENSE). You may use, change and share it, as long as what you share stays under the same licence with its source.
