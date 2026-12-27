# Youthoob+

A YouTube app for Windows without ads. It looks and works like YouTube from the first start, and adds what YouTube leaves out. An Android version is planned.

## Features

- **Watching:** ad-free playback up to 4K, livestreams with chat, Shorts, chapters, subtitles, playlists
- **Your account:** sign in on Google's own page for your Home feed, subscriptions, history, likes and comments
- **Speed:** 0.25x to 4x
- **Sound:** volume boost, equalizer, skipping of silence
- **Extras:** sponsor skipping, dislike counts, transcript search, looping a section, clips and screenshots, downloads
- **Look:** YouTube's design by default, or a true black theme and accent colors
- **Mini player:** keeps playing while you browse, and can be dragged anywhere in the window

## Build it

You need Windows 10 or 11, JDK 22, and [mpv](https://mpv.io). [yt-dlp](https://github.com/yt-dlp/yt-dlp) is optional and helps when the main source fails.

1. Create `local.properties` in this folder:

   ```properties
   youthoob.mpv=C:/Program Files/MPV Player/mpv.exe
   youthoob.ytdlp=C:/path/to/python.exe;-m;yt_dlp
   ```

2. Start the app:

   ```
   gradlew :desktop:run
   ```

| Task | Command |
|---|---|
| Run all tests | `gradlew test` |
| Package the app | `gradlew :desktop:createReleaseDistributable` |

## Modules

| Folder | What it holds |
|---|---|
| `core` | YouTube, accounts, downloads. No Windows code, so Android can use it |
| `windows` | mpv, native windows, encrypted storage |
| `desktop` | The app's screens, in Compose Multiplatform |
| `prototype` | The first playback test, still used to check what works |

More in [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) and [docs/PRD.md](docs/PRD.md).

## Branches

- `main`: finished versions
- `develop`: the next version
- `feature/...` and `fix/...`: one topic each, merged into `develop`

## Built with

[NewPipe Extractor](https://github.com/TeamNewPipe/NewPipeExtractor), [mpv](https://mpv.io), [yt-dlp](https://github.com/yt-dlp/yt-dlp), [Compose Multiplatform](https://github.com/JetBrains/compose-multiplatform), [SponsorBlock](https://sponsor.ajay.app), [Return YouTube Dislike](https://returnyoutubedislike.com)

Not connected to YouTube or Google.
