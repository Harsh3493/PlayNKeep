# TubeNest

Saves YouTube videos (4K to 144p, with or without sound) and MP3s to `Download/TubeNest/Video` and `Download/TubeNest/Audio`. For personal use, installed by APK.

YouTube and YouTube Music also open inside the app, in screens that look and work like theirs, without ads and without an account. Subscriptions, likes, history and playlists stay on the phone. Whatever plays there can be saved with Download, under the video or above the song's time bar. Blocking ads is against YouTube's terms, so keep this off the Play Store.

## Install
Ready-made files are in `dist/`:
- `TubeNest-phone.apk`: any recent phone or tablet
- `TubeNest-older-car-units.apk`: 32-bit Android car screens
- `TubeNest-any-device.apk`: works everywhere, but is much larger

    adb install -r dist/TubeNest-phone.apk

Needs Android 8.0 or newer.

## Build
In Android Studio, open this folder. Release builds are signed with the key in `keystore/`, minified and shrunk by R8.
- Build > Generate Signed App Bundle or APK: the values to fill in are in `keystore/passwords.txt`
- or in a terminal: `./gradlew :app:assembleRelease` (add `-Pabi=armeabi-v7a` or `-Pabi=any` for other devices)
- all three into `dist/`: `tools/release.sh`

Keep a private copy of `keystore/`. Updates signed with another key won't install over the app. Versions up to 1.15 were signed with this Mac's debug key; the files in `dist/` install over those too (Android 13 and newer switch to the new key).
Debug builds are an app of their own (`app.tubenest.debug`), beside the real one. The `trial` build type is the same app at release speed, for trying things on a phone.

`ANDROID_SERIAL=emulator-5554 ./gradlew :app:connectedDebugAndroidTest` runs the tests on an emulator. Without the first part they run on every connected device.

## Where things are
- `core/`: links, file names, format choice, progress. Plain Kotlin, unit tested.
- `download/`: yt-dlp engine, queue, notification service, saving files
- `playback/`: player, Android Auto library
- `watch/`: YouTube's own pages, out of sight, as the engine: they play and answer questions. Ad rules, lock screen controls. The page scripts are in `assets/watch/`
- `tube/`: YouTube's and YouTube Music's lists, the queue, suggestions
- `data/`: downloads, settings, and the person's own subscriptions, likes, history and playlists
- `ui/`: screens. `ui/tube/` is YouTube, `ui/music/` YouTube Music, `ui/player/` the video player
- `docs/design.md`: decisions and what was left out

## Android Auto
Because the app isn't from the Play Store: Android Auto settings on the phone, tap Version 10 times, Developer settings, turn on Unknown sources. Then enable TubeNest under Customize launcher.
