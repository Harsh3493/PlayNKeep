# AGENTS.md

<!-- Maintainers: keep this under 100 lines. Add a line when the same mistake happens twice; remove it when the cause is fixed. -->

PlayNKeep is an Android app (Kotlin, Jetpack Compose) that plays YouTube and YouTube Music without ads and downloads videos and MP3s. One module, `:app`. No account and no server of our own.

## Commands
- Build: `./gradlew :app:assembleDebug`. It becomes `app.tubenest.debug`, beside the real app.
- Unit tests: `./gradlew :app:testDebugUnitTest`. One class: add `--tests 'app.tubenest.WindowTest'`.
- Lint: `./gradlew :app:lintDebug`. Errors fail CI, warnings don't.
- Device tests, one class: `ANDROID_SERIAL=emulator-5554 ./gradlew :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=app.tubenest.DeckTest`
- The whole device suite is slow and needs the internet, because `WatchTest` and `WindowSizesTest` play real videos. Run it once, before you finish.
- Always set `ANDROID_SERIAL`. Without it the tests run on every connected device, which may be somebody's own phone.
- Without `-Pabi` only arm64-v8a is built. Other values: `armeabi-v7a`, `x86_64`, `any`.

## Done means
- Unit tests and lint pass, and so do the device tests of the parts you touched.
- A bug fix starts with a test that fails.
- A changed screen was looked at on a phone upright and turned, on a tablet, and in a small window (about 320 x 480 dp). Decide layouts from `LocalWindowShape`, not from the device or its orientation.
- `CHANGELOG.md` has a line under Unreleased for whatever a user would notice.

## Boundaries
- The app was called TubeNest until 1.24. The application ID, the package, `tubenest.db` and `StartAt.TUBENEST` keep that name: changing one makes it a different app or loses what people saved.
- `keystore/` holds the signing key and its passwords. Leave it out of commits, logs and answers; builds without it are unsigned and that is fine for development.
- Don't edit `app/engine/` by hand. Change `tools/pack-engine.py` and run it.
- Ad rules in `core/AdRules.kt` are data for four known functions. Keep refusing lines that carry code or text instead of adding a way to run them.
- Don't add Google sign-in, analytics or a server. What a person likes or watches stays in `data/Mine.kt` on the device.
- A changed Room entity needs a new version and a migration in `data/Db.kt`, plus a case in `MigrationTest`. Otherwise people lose their downloads list.
- Ask before adding a dependency or a permission.

## Gotchas
- YouTube's page is a hidden WebView that only plays and answers questions (`watch/Watch.kt`). Keep it attached, on the screen and at its large size while it plays. Moving, hiding or resizing it makes the video stall for up to 20 s, so scale the drawing instead, as `PlayerFrame` does.
- The page knows one video. What comes next is `tube/Deck.kt`, which may only be used from the main thread.
- `TubeParser` and `MusicParser` skip what they don't know. A missing shelf is not an exception: save the new answer in `app/src/test/resources/tube/`, take visitor data out of it, and add a case.
- An empty answer from YouTube Music's suggestions depends on the visitor, not on the query. See `stranger` in `assets/watch/bridge.js`.
- `WatchService` must not stop itself when it never saw anything play, or Android ends the app.
- Only one Download button is visible at a time: the floating one stays away wherever a page has its own.
- Lint can't see that `travel()` collects a back gesture, hence the `NoCollectCallFound` suppressions.
- `ShareActivity`, the services and `ArtProvider` look unused but are started through the manifest.

## Read before you start
- Any change in behaviour: find its entry in `docs/design.md`, which says why things are as they are and what was tried and rejected.
- Making a release: `docs/releasing.md`.

## Commits and pull requests
- Conventional Commits: `type(scope): what changed`, for example `fix(player): keep the picture's height after turning`. Types: feat, fix, perf, refactor, test, docs, build, ci, chore. CI checks the first line.
- Say why in the body. One change per commit. Commit as the configured git user only: no `Co-Authored-By` or "Generated with" lines, for agents either.
- In the pull request, say what you tested and on which window sizes.
