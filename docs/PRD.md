# Youthoob+: Product Requirements Document

| | |
|---|---|
| Status | Draft 5: Shorts, playlists, chapters, previews, live chat, and video menus built on Windows |
| Date | 2026-12-25 |
| Platforms | Android, Windows |
| Audience | Owner and family. Source and releases on GitHub |

The app was first called YouAds, and the project folder still has that name.

## 1. Purpose

Youthoob+ is a private app for watching YouTube without ads on a phone and a laptop. It shows the same public videos as YouTube, as soon as they are available there, and offers more control over appearance and playback.

### Goals

1. Play public YouTube videos with no YouTube ads.
2. Feel reliable and polished enough to replace the YouTube app for daily use.
3. Feel familiar: look and work like YouTube from the first launch, with our own style as an option.
4. Offer real customization, starting with a true black theme.
5. Cost nothing to run.

### Non-goals

- App store listing or making money
- Our own servers or accounts on them
- iPhone, iPad, TV, or web versions
- Uploading, commenting, liking, or anything else that writes to YouTube
- Paid movies, members-only videos, or other content that needs an entitlement

## 2. Users

| User | Needs |
|---|---|
| Owner | Full control: themes, quality, speed, downloads, shortcuts |
| Family member | Install once, search, tap, watch. No technical knowledge needed |

Each person uses the app on their own device with their own local data.

## 3. Product principles

- **On-device only.** The app talks directly to YouTube and the few services listed in section 7.
- **Playback comes first.** If playback is broken, fixing it takes priority over features.
- **Simple by default.** Advanced options live in settings.
- **Private.** No analytics. Without a Google sign-in, history and subscriptions stay on the device. With one, YouTube is told what is watched, unless that is switched off in Settings.
- **Sign-in is optional.** Everything except personal feeds works without it, and videos always play without it.

## 4. Features

Priority: **P0** = required for v1. **P1** = planned after v1. **P2** = later, if still wanted.

### 4.1 Finding videos

| ID | Requirement | Priority |
|---|---|---|
| F-01 | Search videos, channels, and playlists, with suggestions and YouTube's own filters, in YouTube's order (built on Windows) | P0 |
| F-02 | Open a video page with title, channel, description, and related videos | P0 |
| F-03 | Open a channel page with YouTube's tabs (Home, Videos, Shorts, Releases, Playlists, Posts and more), a search in the channel, and its details (built on Windows) | P0 |
| F-04 | Open YouTube links shared or pasted into the app | P0 |
| F-05 | Read comments and replies (built on Windows) | P1 |
| F-08 | Write comments and replies through Google's official API, after a one-time setup (built on Windows, not confirmed with a real comment) | P1 |
| F-06 | Home feed: the videos YouTube recommends to the user, with their own topics as buttons, when signed in, and popular topics otherwise | P0 |
| F-07 | Topic feeds: music, gaming, news, sports, live, and podcasts | P0 |
| F-09 | Shorts in an upright player, one after another (built on Windows) | P0 |
| F-10 | Sort comments by top or newest, and channel videos by latest, popular, or oldest (built on Windows) | P0 |
| F-11 | Menu on each video: play next or last in the queue, Watch later, playlist, download, share, not interested, don't recommend channel, report on YouTube (built) | P0 |

### 4.2 Playback

| ID | Requirement | Priority |
|---|---|---|
| P-01 | Play videos without YouTube ads | P0 |
| P-02 | Choose quality manually, or set a default for Wi-Fi and mobile data | P0 |
| P-03 | Speed from 0.25x to 4x in fine steps | P0 |
| P-04 | Subtitles, including auto-generated ones when available | P0 |
| P-05 | Fullscreen, and resume from the last position | P0 |
| P-06 | Background audio with lock-screen controls, with or without a small window (built on Android) | P0 |
| P-07 | Picture-in-picture (Android, built) and mini player (built on both) | P1 |
| P-08 | Playlists and autoplay, with autoplay on by default as on YouTube, and a switch to turn it off | P1 |
| P-09 | Skip creator sponsor segments: times from SponsorBlock, or found by what is said in English and Hindi videos, with a button to go back (built) | P1 |
| P-10 | Gestures (Android) and keyboard shortcuts (Windows) | P1 |
| P-11 | Livestream playback | P1 |
| P-12 | Chapters, and preview pictures over the timeline (built on Windows) | P0 |
| P-13 | Silent preview when the mouse rests on a video, or when a list on the phone rests, with an off switch (built on both) | P0 |
| P-14 | Read live chat. Writing opens youtube.com. (built on Windows) | P1 |
| P-15 | Search what is said in a video and jump to that moment, from written or automatic subtitles (built on Windows) | P1 |
| P-16 | Dislike counts, estimated by Return YouTube Dislike, with an off switch (built on Windows) | P1 |
| P-17 | Audio tools: volume boost up to 300%, equalizer with 5 bands and presets, and skipping of silence (built on both) | P1 |
| P-18 | Repeat a part of a video, and save it as an MP4 clip of up to 5 minutes (built on both) | P1 |
| P-19 | Save a screenshot of the video (built on Windows) | P1 |
| P-20 | When YouTube refuses the ad-free player, play the video in YouTube's own player inside the app, with its ads, and say so. The app does not get around YouTube's bot check (built on Windows) | P1 |
| P-29 | When YouTube asks unknown visitors to sign in, let the user sign in on Google's own page inside the app, and go on in YouTube's own player with that sign-in (built on Windows; planned on Android, where a test showed that Google's page allows it) | P0 |
| P-30 | On phones, lower the quality by itself when the phone or the internet cannot keep up, unless the user picked one (built on Android) | P0 |
| P-21 | Keep the backup tool yt-dlp up to date, with an off switch (built on Windows) | P1 |
| P-22 | Skip intros and "please subscribe" reminders that viewers marked, each with its own switch (built on both) | P1 |
| P-23 | Sleep timer: pauses after a chosen time or when the video ends (built on both) | P1 |
| P-24 | Show the most replayed parts above the progress bar, when YouTube has data (built on both) | P2 |
| P-25 | Honest titles, written by viewers for DeArrow. Off at first (built on both) | P2 |
| P-26 | Incognito: nothing that is watched goes into the history (built on both) | P1 |
| P-27 | A color of its own for every look, picked or mixed, also for the lights behind Glass and Aurora (built on both) | P1 |
| P-28 | Sort a channel's videos, Shorts and livestreams by latest, popular and oldest, also where YouTube offers no order (built on both) | P1 |

### 4.3 Library

| ID | Requirement | Priority |
|---|---|---|
| L-01 | Subscribe to channels locally | P0 |
| L-02 | Subscription feed, newest first | P0 |
| L-03 | Watch history that can be paused or cleared | P0 |
| L-04 | Local playlists and Watch Later | P0 |
| L-05 | Import subscriptions from a Google Takeout file | P0 |
| L-06 | Back up and restore all local data as one file | P0 |
| L-07 | Download video or audio for offline viewing, Shorts too, with playlists kept on the device (built on both) | P1 |
| L-08 | New-video notifications for subscribed channels (built on Windows) | P1 |
| L-10 | Optional Google sign-in for the home feed, subscriptions, history, watch later, and liked videos | P0 |
| L-11 | Tell YouTube what the signed-in user watches, so the home feed learns, with an off switch | P0 |
| L-13 | Subscribe, like, dislike, and save to Watch later on the signed-in account | P0 |
| L-12 | No promoted videos in any feed | P0 |
| L-14 | Create and delete playlists on the signed-in account, and save videos to them (built on Windows). YouTube refuses to create playlists through the TV sign-in, so creating them needs the same one-time setup as comments (F-08); not confirmed with a real playlist yet | P0 |
| L-09 | Sync phone and laptop over home Wi-Fi | P2 |

### 4.4 Appearance and control

| ID | Requirement | Priority |
|---|---|---|
| A-01 | Themes: light, dark, true black (`#000000`), and follow system | P0 |
| A-08 | YouTube-style layout by default, with the Youthoob+ style as an option | P0 |
| A-02 | Choose the accent color | P0 |
| A-03 | Hide Shorts throughout the app | P0 |
| A-04 | Hide related videos or comments | P1 |
| A-09 | A Glass look for every screen, with real blur only where the device is fast enough (built) | P1 |
| A-10 | Three more looks for every screen: Aurora (moving colors), Paper (bright and calm, with text sizes) and Cinema (black, with large pictures) (built) | P1 |
| A-05 | Adjust layout density and thumbnail size | P1 |
| A-06 | Switch themes on a schedule | P1 |
| A-07 | Daily watch-time reminder | P2 |

## 5. Quality targets

These are initial targets, to be checked against prototype measurements.

| Area | Target |
|---|---|
| Playback start | Within 3 seconds for 9 in 10 videos on home Wi-Fi |
| Playback success | At least 95% of a fixed set of public test videos |
| App launch | Usable within 2 seconds on the family's devices |
| New uploads | Available on refresh once YouTube exposes them |
| Notifications | Typically within 30 minutes; Android may delay background checks |
| Data safety | App updates never erase the library |
| Errors | Clear message and a retry option, never a blank screen |

## 6. Technical direction

Details belong in the architecture document. This is the starting position:

- Kotlin Multiplatform with Compose Multiplatform for shared logic and UI
- NewPipe Extractor as the first source of YouTube data
- Media3 for Android playback; a Windows player to be chosen in the prototype
- SQLite for local data

**Key design rule:** extraction and playback sit behind our own interfaces. If one method stops working, we can replace it without rewriting the app. On Windows, yt-dlp is a candidate fallback.

## 7. External services

| Service | Use | If unavailable |
|---|---|---|
| YouTube | Search, metadata, and video | App shows an error; library and downloads still work |
| SponsorBlock | Times of sponsors, intros and reminders | Video plays normally without skipping |
| DeArrow | Titles written by viewers | The original titles stay |
| Return YouTube Dislike | Estimated dislike counts | No count beside the dislike button |

## 8. Risks

| Risk | Impact | Response |
|---|---|---|
| YouTube changes how video is delivered. It is moving toward a protocol called SABR and per-video tokens | Playback breaks or loses quality options | Test this first; replaceable extraction; keep libraries updated |
| YouTube rate-limits or blocks requests | Temporary playback failures | Fetch only what is needed, cache metadata, and back off on errors |
| Use conflicts with YouTube's terms | Access could be blocked | Private use and no public release |
| Google does not approve of other apps signing in as a TV | Sign-in stops working, or the account is restricted | Use a spare account first; use the sign-in only for feeds, watch reports, comments, and account buttons, never to fetch the video itself; reports can be switched off |
| Android restricts apps from unverified developers. Global rollout is planned for 2027 | Extra steps to install on family phones | Install by ADB, Android's advanced flow, or a free limited-distribution account; recheck the rules before family rollout |
| NewPipe Extractor uses the GPL license | Sharing the app carries source-code obligations | Make the source available to family members who receive it |

## 9. Milestones

| # | Milestone | Done when |
|---|---|---|
| M0 | Playback prototype | A fixed set of 20 varied public videos is tested on Android and Windows, with at least 19 playing ad-free on each at 720p or the best quality offered, whichever is lower |
| M1 | Watch | Search, video and channel pages, and core playback work on both platforms |
| M2 | Library | Subscriptions, history, playlists, import, and backup work |
| M3 | v1 | All P0 items pass, themes are finished, and family devices are set up |
| M4 | Extras | P1 features added in order of family demand |

M0 is a go/no-go gate. If it fails, we revisit the extraction approach before building the app.

## 10. v1 acceptance

- Every P0 requirement passes on one Android phone and one Windows laptop.
- The quality targets in section 5 are met, or a miss is explicitly accepted.
- A family member can find and play a video without help.
- The owner uses it as their main YouTube app for one week without a blocking bug.

## 11. Open questions

1. Which Android versions do the family's phones run?
2. Family members receive updates from the GitHub releases. The app tells them about a new version and downloads it (decided and built on both).
3. Does the spare account's feed work well enough to use the main account?

## 12. Next documents

- **SRS:** detailed behavior, edge cases, and data rules, written after M0
- **Architecture:** modules, data model, and failure handling, written after M0
- **UI/UX design:** screens, navigation, and theme system
- **Test plan:** test videos, device list, and release checklist
