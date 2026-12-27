# Security

## Reporting
Please don't open a public issue. Use **Security > Report a vulnerability** in this repository, which only the maintainers can read. You can expect an answer within a week.

Only the latest release gets fixes.

## What matters most here
- **The hidden YouTube page.** Scripts of ours run only on `m.youtube.com` and `music.youtube.com`. Ad rules from the internet are data for four known functions; a way to run code through them is a vulnerability.
- **Links from other apps.** Anything shared to PlayNKeep must not reach files or settings.
- **Updates of yt-dlp.** They come from yt-dlp's own GitHub releases.
- **Privacy.** Likes, history, playlists and searches never leave the device. If they do, that is a vulnerability.

## Checking a download
Each release has `SHA256SUMS.txt`. Compare with `shasum -a 256 <file>`.
