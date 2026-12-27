# Contributing

Thank you for helping. Bug reports, ideas, translations of the README and code are all welcome.

## Reporting
Use the issue forms. A link to the video and your Android version often decide whether a problem can be found. Report security problems as described in [SECURITY.md](SECURITY.md).

## Building
You need JDK 17 or newer and the Android SDK; Android Studio brings both.

```bash
git clone https://github.com/Harsh3493/PlayNKeep.git
cd PlayNKeep
./gradlew :app:assembleDebug
```

The debug app installs beside the released one. For another CPU than arm64, add `-Pabi=x86_64`, `-Pabi=armeabi-v7a` or `-Pabi=any`.

## Changing code
1. For anything larger than a fix, open an issue first, so that nobody works for nothing.
2. Read the entry in [docs/design.md](docs/design.md) for the part you change. It says what was tried before.
3. Add a test. Parsers, formats and layout sums are plain Kotlin in `app/src/test`; screens and gestures are in `app/src/androidTest`.
4. Look at changed screens on a phone upright and turned, on a tablet and in a small window.
5. Run `./gradlew :app:testDebugUnitTest :app:lintDebug`.

[AGENTS.md](AGENTS.md) has all commands and the traps, for people as well as for coding agents. If an agent wrote your change, you are still the one who understands and tested it.

## Commit messages
[Conventional Commits](https://www.conventionalcommits.org/en/v1.0.0/):

```
fix(player): keep the picture's height after turning

The height was measured before the bars were hidden, so a strip stayed
empty below the video.
```

| Type | For |
|---|---|
| `feat` | something new for the person who uses the app |
| `fix` | something that was broken |
| `perf`, `refactor` | faster, or simpler, with the same behaviour |
| `test`, `docs` | tests, documents |
| `build`, `ci`, `chore` | Gradle, GitHub Actions, everything else |

Common scopes: `youtube`, `music`, `player`, `download`, `ads`, `settings`, `ui`, `car`, `release`. A change that breaks something gets `!` before the colon and a `BREAKING CHANGE:` line at the end.

By contributing you agree that your work is published under the [GPL-3.0](LICENSE).
