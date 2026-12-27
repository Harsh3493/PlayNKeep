# Releasing

Releases are signed on the maintainer's computer. The key never goes to GitHub, so there is no workflow that builds them.

1. In `app/build.gradle.kts`, raise `versionCode` by one and set `versionName` by [Semantic Versioning](https://semver.org).
2. In `CHANGELOG.md`, turn Unreleased into the version and its date. Add `fastlane/metadata/android/en-US/changelogs/<versionCode>.txt`, at most 500 characters. Set the version in the README's release badge. (It is written by hand because shields.io can't see a private repository. Once this one is public, `https://img.shields.io/github/v/release/Harsh3493/TubeNest` keeps itself up to date.)
3. Run the unit tests, lint and the whole device suite.
4. Commit as `chore(release): 1.24.0`, then tag: `git tag -a v1.24.0 -m "TubeNest 1.24.0"`.
5. `tools/release.sh` writes to `dist/`:

   | File | For |
   |---|---|
   | `TubeNest-<version>-arm64-v8a.apk` | phones and tablets since about 2017 |
   | `TubeNest-<version>-armeabi-v7a.apk` | old 32-bit phones and many car screens |
   | `TubeNest-<version>-x86_64.apk` | emulators and Chromebooks |
   | `TubeNest-<version>-universal.apk` | everything, but much larger |
   | `SHA256SUMS.txt` | checksums of the four |

6. `git push --follow-tags`, then `gh release create v<version> dist/TubeNest-<version>-*.apk dist/SHA256SUMS.txt --title "TubeNest <version>" --notes-file <notes>`.

## The key
`keystore/` is ignored by git and holds the key and its passwords. Keep a private copy: without it, nobody can update the installed app. It has to contain `keystore.properties` with `storeFile`, `storePassword`, `keyAlias` and `keyPassword`.

Versions up to 1.15, from before the first public release, were signed with a debug key. `tools/release.sh --old-key` also writes copies to `dist/old-key/` that install over those, and over any version on Android 12 and older that was updated from them. `tools/signing-lineage` is the old key's permission for that and holds no secret.
