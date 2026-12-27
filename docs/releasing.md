# Releasing

Releases are signed on the maintainer's computer. The key never goes to GitHub, so there is no workflow that builds them.

1. In `app/build.gradle.kts`, raise `versionCode` by one and set `versionName` by [Semantic Versioning](https://semver.org). Put the same version into the release badge at the top of `README.md`; `ReleaseTest` fails until both agree, and until the changelog has it.
2. In `CHANGELOG.md`, turn Unreleased into the version and its date. Add `fastlane/metadata/android/en-US/changelogs/<versionCode>.txt`, at most 500 characters. Look whether the pictures in `fastlane/metadata/android/en-US/images`, which the README shows too, still look like the app, and take new ones where they don't.
3. Run the unit tests, lint and the whole device suite.
4. Commit as `chore(release): <version>`, then tag: `git tag -a v<version> -m "PlayNKeep <version>"`.
5. `tools/release.sh` writes to `dist/`:

   | File | For |
   |---|---|
   | `PlayNKeep-<version>-arm64-v8a.apk` | phones and tablets since about 2017 |
   | `PlayNKeep-<version>-armeabi-v7a.apk` | old 32-bit phones and many car screens |
   | `PlayNKeep-<version>-x86_64.apk` | emulators and Chromebooks |
   | `PlayNKeep-<version>-universal.apk` | everything, but much larger |
   | `SHA256SUMS.txt` | checksums of the four |

6. `git push --follow-tags`, then `gh release create v<version> dist/PlayNKeep-<version>-*.apk dist/SHA256SUMS.txt --title "PlayNKeep <version>" --notes-file <notes>`.

The app finds the release by itself (`update/Updater.kt`). For that, the tag has to be `v<version>`, the file names have to end in `-<cpu>.apk`, and the release must not be a draft or a pre-release. Every installed app offers it within a day, so publish only what was tested.

## The key
`keystore/` is ignored by git and holds the key and its passwords. Keep a private copy: without it, nobody can update the installed app. It has to contain `keystore.properties` with `storeFile`, `storePassword`, `keyAlias` and `keyPassword`.

Versions up to 1.15, from before the first public release, were signed with a debug key. `tools/release.sh --old-key` also writes copies to `dist/old-key/` that install over those, and over any version on Android 12 and older that was updated from them. `tools/signing-lineage` is the old key's permission for that and holds no secret.
