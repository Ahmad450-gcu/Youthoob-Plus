# Youthoob+

A YouTube app for Windows and Android without ads. It looks and works like YouTube from the first start, and adds what YouTube leaves out.

## Features

- **Watching:** ad-free playback up to 4K, livestreams with chat, Shorts, chapters, subtitles, playlists
- **Your account:** sign in on Google's own page for your Home feed, subscriptions, history, likes and comments
- **Speed:** 0.25x to 4x
- **Sound:** volume boost, equalizer, skipping of silence
- **Extras:** skipping of sponsors, intros and "please subscribe" reminders, a sleep timer, incognito, the most replayed graph, honest titles, dislike counts, transcript search, looping a section, clips and screenshots, downloads with your own playlists, and a notice with a download button when a new version is out
- **Look:** YouTube's design by default. In Settings: four more looks for every screen (Glass, Aurora, Paper, Cinema), a true black theme and accent colors
- **Hover previews:** play in the list, with sound, subtitles and a timeline
- **Mini player:** keeps playing while you browse, and can be dragged anywhere in the window

## Install it

### Windows

Download the `.exe` from [Releases](https://github.com/Ahmad450-gcu/Youthoob-Plus/releases) and open it. Everything the app needs is inside. It works on 64-bit Windows 10 and 11, and needs no administrator.

Windows may say "Windows protected your PC", because the app has no paid certificate. Click **More info**, then **Run anyway**.

### Android

Open [Releases](https://github.com/Ahmad450-gcu/Youthoob-Plus/releases) on the phone, download the `.apk` and open it. It works on Android 8 and newer. Android asks once whether the browser may install apps, because this one does not come from the Play Store.

The Android version is new. Writing comments is only on Windows for now.

## Build it

You need Windows 10 or 11, JDK 22, and mpv, which goes into the app: `winget install shinchiro.mpv`. The build downloads the other programs itself and checks that they are the expected files.

```
gradlew :desktop:run
```

| Task | Command |
|---|---|
| Run all tests | `gradlew test` |
| Make the installer | `gradlew :desktop:packageReleaseExe` |
| Make the Android app | `gradlew :android:assembleRelease` |

## Modules

| Folder | What it holds |
|---|---|
| `core` | YouTube, accounts, downloads. Used by both apps |
| `shared` | Small parts of the screens that both apps use |
| `android` | The Android app. Built when `local.properties` names an Android SDK |
| `windows` | mpv, native windows, encrypted storage |
| `desktop` | The app's screens, in Compose Multiplatform |
| `prototype` | The first playback test, still used to check what works |

More in [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) and [docs/PRD.md](docs/PRD.md).

## Branches

- `main`: finished versions
- `develop`: the next version
- `feature/...` and `fix/...`: one topic each, merged into `develop`

## Built with

[NewPipe Extractor](https://github.com/TeamNewPipe/NewPipeExtractor), [mpv](https://mpv.io), [yt-dlp](https://github.com/yt-dlp/yt-dlp), [Compose Multiplatform](https://github.com/JetBrains/compose-multiplatform), [SponsorBlock](https://sponsor.ajay.app), [DeArrow](https://dearrow.ajay.app), [Return YouTube Dislike](https://returnyoutubedislike.com)

## License

[GNU General Public License, version 3](LICENSE). The programs and libraries inside have their own, listed in [THIRD-PARTY.md](THIRD-PARTY.md).

Not connected to YouTube or Google.
