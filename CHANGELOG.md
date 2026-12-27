# Changelog

All notable changes, in the format of [Keep a Changelog](https://keepachangelog.com/en/1.1.0/). Versions follow [Semantic Versioning](https://semver.org).

## [Unreleased]

## [1.28.0] - 2026-12-27
### Added
- Picture-in-picture for YouTube: leaving the app while a video plays shows it in a small window over other apps. It can be turned off in YouTube's settings.
- Background playback, a switch in YouTube's settings. Turned off, a video pauses when the screen goes off or you leave the app.
- If YouTube or Music opens first, a new version of PlayNKeep is offered there too, in a dialog. It is made of glass where Liquid Glass is on.

### Changed
- YouTube and YouTube Music each keep their own small player. Going from one to the other stops what plays and shows what you played there last, ready to go on.
- Swiping the small video down closes it and stops the video, as in YouTube.

## [1.27.0] - 2026-12-27
### Added
- Liquid Glass for YouTube and for YouTube Music: clear, floating bars, a glass small player and see-through menus. Both are off until you turn them on, each in its own settings.

### Fixed
- The covers at the top of YouTube Music's Home no longer end in a page that is mostly empty.
- The clock and battery stay readable over YouTube Music after a setting is changed.

## [1.26.0] - 2026-12-27
### Added
- PlayNKeep finds its own new versions. It looks on GitHub once a day and shows a card on Home and one notification. Update downloads the right file, checks it and opens Android's install window
- App update in Settings, with a button that looks for a new version right away

## [1.25.0] - 2026-12-27
### Changed
- TubeNest is now called PlayNKeep. It installs over TubeNest and keeps your downloads, playlists, likes and settings.
- New downloads go to `Download/PlayNKeep`. Earlier ones stay in `Download/TubeNest` and still play in the app. A folder you chose yourself stays as it is.

## [1.24.1] - 2026-12-27
### Fixed
- With YouTube or Music set to open first, a tap on the app's icon opens it again on every visit, also after leaving with the Home key.
- Back on TubeNest's own Home leaves the app again after YouTube or Music was open.

## [1.24.0] - 2026-12-27
### Added
- YouTube and YouTube Music on tablets and turned phones: a bar at the side, several videos and songs next to each other, and the next videos beside the one that plays.
- The song's page in landscape, with the cover beside the buttons, and in small windows, with a small cover.
- An APK of its own for x86_64, and checksums for every release.

### Changed
- Search results fill their lines on wide screens.
- In split screen and floating windows, the app no longer turns the screen or goes full screen by itself.
- Songs are no longer forced upright.

### Fixed
- In low windows, TubeNest's Home shows both big buttons at once, and the song's buttons no longer run into the queue.
- The Subscribe button is no longer cut off in narrow windows.

## [1.23.1] - 2026-12-27
### Added
- Settings for YouTube and for YouTube Music of their own, with pausing and clearing each history.
- A button that leads from one to the other, and a choice of what opens first.
- Double tap on a song's cover skips 10 seconds.

### Fixed
- Suggestions while typing in YouTube Music, which stayed empty for some people.

## [1.22] - 2026-12-27
### Added
- The queue rests half open under the cover and scrolls there, with the mix's filters above it, as in YouTube Music.

## [1.21] - 2026-12-26
### Changed
- YouTube's screens follow the current YouTube app. The small video can be dragged to any corner.
- Only one Download button is visible at a time.

### Fixed
- The app could end when a notification came too late.

## [1.20] - 2026-12-26
### Changed
- Song page, queue, lyrics and menu follow YouTube Music. Both players stay under the finger while they shrink.

## [1.19] - 2026-12-26
### Added
- Own screens for YouTube and YouTube Music instead of their web pages.
- Subscriptions, likes, history, playlists and suggestions, kept on the device.

## [1.18] - 2026-12-26
### Added
- YouTube and YouTube Music inside the app without ads, with background play and a floating Download button.

## [1.17] - 2026-12-26
First version in this repository: downloads of videos and MP3s, playlists, parts of videos, 5.1 sound, colour themes, Liquid Glass and Android Auto.

[Unreleased]: https://github.com/Harsh3493/PlayNKeep/compare/v1.28.0...HEAD
[1.28.0]: https://github.com/Harsh3493/PlayNKeep/releases/tag/v1.28.0
[1.27.0]: https://github.com/Harsh3493/PlayNKeep/releases/tag/v1.27.0
[1.26.0]: https://github.com/Harsh3493/PlayNKeep/releases/tag/v1.26.0
[1.25.0]: https://github.com/Harsh3493/PlayNKeep/releases/tag/v1.25.0
[1.24.1]: https://github.com/Harsh3493/PlayNKeep/releases/tag/v1.24.1
[1.24.0]: https://github.com/Harsh3493/PlayNKeep/releases/tag/v1.24.0
