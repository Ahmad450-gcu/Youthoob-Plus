# Youthoob+ architecture

How the Windows and Android apps are built. The features and targets are in [PRD.md](PRD.md).

## Parts

| Module | What it does | Used on Android? |
|---|---|---|
| `core` | Finds videos and gets playable links from YouTube | Yes |
| `windows` | Controls the mpv player, passes on livestream lists, and runs yt-dlp as a backup and keeps it up to date, and shows YouTube's own player | No |
| `desktop` | The Windows app: screens, settings, player controls | No. Android has its own screens. |
| `shared` | Source files that both apps compile: channel pictures, watch reports, icons | Yes |
| `android` | The Android app: screens for a phone, and playback with Media3 | Yes |
| `prototype` | Command-line tools for checking that YouTube still works | No |

There is no server. The app talks directly to YouTube.

## Opening a video

1. A video saved on this computer plays from its file. Otherwise `NewPipeVideoSource` asks YouTube for the links, in one request. The description and related videos load separately, so playback does not wait for them.
2. If that fails, `FallbackVideoSource` tries again after a connection problem, then `KidsLoader` (needed for kids' videos), then yt-dlp. Deleted and private videos show their message at once.
3. `PlayerController` gives the links to mpv, which draws inside the app's window. mpv stays open between videos.
4. Meanwhile, `StreamResolver` checks that YouTube really serves the links. Refused links still play the first part of a video, so playback need not wait. If they are refused, it gets new ones and switches over, and uses the HLS version if that fails too.

Resting the mouse on a video for a quarter of a second starts the search for links early. Prepared links are kept for 10 minutes.

### What makes it start quickly

- **One visitor number.** YouTube gives each new visitor a number. In our test, 1 number in 8 had most of its links refused, and the others none. The app keeps a number that works and replaces one that does not. It checks this when it opens.
- **A rehearsal.** When the app opens, mpv plays a moment of a test video, silent and out of sight. This gets the graphics card's decoder and the speakers ready, which saved about 0.6 seconds on the first video.
- **The older Windows decoder up to 1080p** (`dxva2-copy`). With the usual one, the graphics driver of the test laptop spent 1.4 to 1.7 seconds answering questions at every start. Higher qualities still use the usual one.
- **mpv's `fast` profile.** On a 1080p, 60 fps clip, the usual profile dropped 183 of about 300 pictures on the test laptop, and this one 24.
- **The final server, found once.** YouTube keeps less popular videos far away and redirects every request for them. `StreamResolver.settle` follows the redirect while the links are prepared, instead of mpv doing it for each 4 MB.
- **A cover instead of a stop.** Between two videos, `VideoFrame.covered` puts black over the old picture. Stopping mpv would also close the speakers, which takes half a second.
- **Short livestream lists.** YouTube lists hours of a livestream, about 900 KB each time. `LiveRelay` gets the list compressed and gives mpv only the last few minutes. It answers only this computer. The list is requested as soon as the links are ready.

## The video page

- The page scrolls as one piece. The video, title, comments, and suggestions are all on it, and the player stays open when scrolled out of sight.
- In wide windows a strip of buttons at the right edge opens the description, comments, or transcript in a panel (`WatchPanels.kt`), as youtube.com does for signed-in users. The strip and the panel stay in place while the page scrolls, and the suggestions move below the video. Narrow windows, theater mode, and the Simple layout keep the description under the video.
- The You page (`YouScreen.kt`) takes its tint from the user's picture. The name and @handle come with the account; the website is asked for the channel behind the handle.
- There is one player for the whole app (`PlayerLayer`), above every screen. Screens only say where the video should be, so it can move to the corner as the mini player without stopping. `PlaybackSession` holds what belongs to one video, such as reports and the countdown.
- The controls appear over the video in a window of their own. In Youthoob+ style they stay below it.
- The video is a native window, which Compose cannot crop. `VideoFrame` does it instead: it shrinks as the page scrolls, so the video never covers the search bar. The app places it by hand while the page is laid out, because Compose's `SwingPanel` moved it a step late. It shrinks before the page is drawn and grows after it, so it never covers the text below.
- Scroll position and playing time change all the time, so the page only reads them through `derivedStateOf`. Reading them directly redraws the whole page. Videos are not prepared while the page scrolls. `-Dyouthoob.frames=true` logs how smoothly the window draws.
- The player is always 16:9 (`videoSize`), so its edges line up with the title. The glow behind it is the video's picture, shrunk to a few pixels and stretched.
- **Previews** use the same mpv, without sound. Opening the previewed video goes on from there.
- **Channel pages, playlists, and search** come from the website's own replies (`YouTubeWeb`, `WebRows`). `WebRows` turns them into entries in YouTube's order: videos, channels, playlists, shelves, and posts. NewPipeExtractor steps in when such a reply can't be read.
- **Shorts, filtered search, comment sorting, and live chat** come from `YouTubeWeb`, which asks as youtube.com does without an account.
- Comments load when the reader gets near them, and more load further down.
- **Writing comments** uses Google's official YouTube Data API (`CommentAccount`, `CommentService`). The TV sign-in cannot do it: YouTube answers 403, and its Google project has the official API switched off. So the user creates a free key in their own Google project once, and signs in for comments in the browser (`LocalReturn` receives the answer). The key and sign-in are stored encrypted in `comments.bin`. The free limit is 10,000 units a day, and a comment costs 50.
- **Liking a comment** is not offered by Google's API, and YouTube refused it with the TV sign-in, so the button opens the comment on youtube.com.
- **Sponsors:** `SponsorBlock` gets the times that viewers sent in. It sends only the first 4 characters of a fingerprint of the video ID, so the service cannot tell which video is watched. When nobody marked a video, `SponsorFinder` listens for sponsors on the device: once the video plays, it loads the subtitles in the video's own language, scores every 5 seconds of speech for how much it sounds like an advertisement, and divides the video where the scores change. It learned that from about 350 English and Hindi videos with marked sponsors (`tools/sponsors/learn.py` measures it and writes `sponsors.bin`). It prefers to miss a sponsor over skipping the real video, and each part is skipped only once, with a button to go back.
- **Intros and reminders:** come from the same request, each with a switch of its own. Unlike sponsors, they are never guessed.
- **Honest titles:** `HonestTitles` asks DeArrow, which belongs to SponsorBlock and gets the same short fingerprint. Off at first. `titleOf` asks only for cards that stay in view for a moment, four at a time, and stops after three failures.
- **Most replayed:** the graph is part of the answer that `loadPage` gets anyway, so it costs no request.
- **Hidden channels:** `HiddenChannels` keeps them in a file on the device and takes them out of Home and suggestions. YouTube is told too when the feed came with a key for it, which is not certain (see "Not solved yet").
- **Incognito** stops the watch reports, also for a video that is still open when it is switched off again. Home stays the user's own.
- **Dislikes:** `ReturnYouTubeDislike` asks a free outside project, once the video plays. Unlike SponsorBlock, that project learns the ID of each opened video, but nothing about the account. It sends zeros for videos it does not know, which the app treats as no count.
- **Transcript:** `Transcript` reads the WebVTT subtitles that the player uses too. Automatic subtitles repeat each line while they scroll, so repeats are taken out. Searching ignores capitals, accents, Arabic and Urdu vowel marks, and punctuation, and finds words that go on in the next line.
- **Audio tools:** `Sound` turns the settings into mpv filters, with a limiter last so that louder sound does not crackle. Plain sound has no filters. For silence, a small script inside mpv (`SilenceScript.kt`) plays quiet parts at 5x. It is loaded only when switched on. The app keeps the speed the user chose apart from mpv's own, which changes during silence.
- **Repeating and clips:** `Section` holds the chosen part. mpv repeats it with its A-B loop. `ClipMaker` starts a second, hidden mpv that writes H.264 and AAC, which phones and WhatsApp can play. Clips and screenshots go to `Videos\Youthoob+\Clips` and `Videos\Youthoob+\Screenshots`.
- **The same on Android:** `Equalizer` (shared) has the filters that mpv uses, and `EqualizerProcessor` puts it between Media3's decoder and the speaker. Android's own equalizer differs from phone to phone. `ClipSaver` uses Media3's Transformer to cut exactly and write H.264 and AAC, in at most 1080p and with all pictures of the video, or half of them when it has 60 a second and the user wants a smaller file, first to the app's own folder and then to `Movies/Youthoob+/Clips`. `DownloadService` keeps the app alive meanwhile.
- **Shorts on Android** ask for their numbers at the same time as for the video. While one plays, the links and numbers of the next are loaded, and the last six stay known.
- **Ambient glow:** off unless switched on in Settings, and only in dark themes.
- Subtitles are downloaded when chosen, saved as `current.vtt`, and handed to mpv.
- When a video ends, the next one starts after 5 seconds unless autoplay is off. In a playlist, that is the playlist's next video.

## The Android app

- **One player:** `PhonePlayer` holds the ExoPlayer of the open video. `PlaybackService` lends it to the system, which shows the controls in the notification and on the lock screen, and keeps the video playing in the background. The picture is not downloaded there.
- **Videos that play in lists:** `Previews` in `Parts.kt` waits until the list has rested for a second, then plays the first video whose picture is whole on the screen. They have a second `PhonePlayer`, made with `preview = true`: silent, no notification, at most 480p and 12 seconds ahead. It asks for the speaker only when the user turns the sound on, so music from another app goes on. Opening the video reuses its links and goes on from the same moment.
- **Pieces:** `PiecesDataSource` asks for 2 MB at a time, because YouTube slows down open-ended requests.
- **Quality:** `PhoneTracks` offers only what the phone's hardware can decode. "Auto" picks the short side of the screen, up to 1080p.
- **Web requests** go through `Web`. Windows uses Java's own client and Android OkHttp, since Android lacks Java's.
- **Backup:** `KidsLoader` works on Android. yt-dlp does not run there, so it is left out.
- **Sign-in** is the same as on Windows. It is stored encrypted, with a key that never leaves the phone's key store.
- **Video page:** `WatchLayer` lies above every page and moves one video between the full page and the small window.
- **Layout:** sizes were measured on m.youtube.com, signed out, at 360 dp. The phone's own font size still applies.
- **Tabs:** `Pages` in `MainActivity.kt` keeps the first page of Home, Subscriptions and You, and the page that is open in each, alive behind the one on screen, without measuring or drawing them. Building a page anew froze the test phone for 150 to 250 ms at every change; now it is about 50 ms on a fresh install, and 30 ms once Android has compiled the app. A waiting page sees `LocalPageShown` as false and must neither play nor load. Shorts is built anew, because it holds a player.
- **Previews end without waiting:** the player would block the app until the decoder lets go of its picture (136 ms on the test phone). `PhonePlayer.showOn(TextureView)` therefore keeps the picture for 0.6 s longer than its view.
- **Decoders:** MediaTek calls its `...SW.VP9` decoder hardware, though it runs on the processor. `PhoneTracks` goes by the name as well, and phones without a VP9 chip play H.264.
- **Compiling:** `baseline-prof.txt` lists what Android should compile ahead. For an APK from outside the store it does so while the phone is idle and charging, so a fresh install is slower at first (2.5 s to open instead of 0.8 to 1.3 s).
- **Loading Home again:** YouTube mostly repeats itself, so `SearchPage.newFirst` (also on Windows) looks up to three pages further and puts new videos first.
- **Writing comments (Android):** `WriteBox` stands where the user touched. `AppState.send` shows the comment at once and posts it meanwhile. If YouTube refuses it, the draft comes back with the reason.
- **Without internet (Android):** `isConnectionLoss` tells a lost connection from a video that cannot play. `AppState.play` then waits for the connection with the loading circle, and goes on from the same place.
- **Speed:** measure only the release build. On the test phone, the debug build needs 14 seconds to open and the release build 1.1 to 1.2.

## Feeds and Google sign-in

- `TvFeeds` asks YouTube for feeds the way its TV website does, because only that version accepts a sign-in by code. Signed-out viewers get no home feed from YouTube, so the app mixes public topics.
- `GoogleAccount` gets a short code from Google. The user enters it on Google's page, so the app never sees the password.
- Google then gives the app a long-lived key. `ProtectedFile` stores it encrypted by Windows, for this Windows user only.
- The key is sent only to YouTube, with feed requests, watch reports, and account buttons. Search and fetching the video never use it.
- **Watch reports:** `WatchTracker` follows the open video and leaves out skipped and paused parts. `TvWatchReporter` sends each part about every 20 seconds, using the links YouTube gives its TV app. YouTube only gives those links to a request with the 8-digit version number from the "tcl" edition of its player script. A failed report is logged and never disturbs the video. The switch in Settings stops all of this.
- **Account buttons:** `TvAccountActions` subscribes, rates, and changes Watch later. The button changes at once, and changes back with a message if YouTube refuses.
- **Ads in feeds:** a signed-in home feed contains promoted videos. `withoutAds` removes every entry inside or marked with an ad name, such as `adSlotRenderer`, and logs what it removed.

- **Followed channels** come from the tabs in the Subscriptions feed. The channel ID is inside the encoded link of each tab.

### The sign-in on YouTube's website

One sign-in on Google's own page inside the app does what the TV sign-in cannot: the same Home as on youtube.com, comments, and new playlists, without any setup. It also lets refused videos play.

- **The session stays in the web component** (WebView2 on Windows, WebView on Android). A hidden page on youtube.com asks YouTube, and `WebsiteSession` hands only the answer to the app. The app never sees the password, the cookies, or what is made from them.
- **`WebsiteAccount`** asks for Home, Subscriptions and topics, writes comments and replies, makes and deletes playlists, and passes on "Not interested" and "Don't recommend channel". `AccountFeeds`, `WebsiteActions` and `WebsiteCommenting` use it where they can, and the TV sign-in otherwise.
- **The TV sign-in** is still used for history, lists, likes, subscribing and watch reports. It happens in the same window, where its code is confirmed.
- **Accounts without a channel** cannot comment on YouTube. The app then offers YouTube's own page for creating one.
- The ad-free player still asks for videos without the account.
- `WebsiteOffer` on Home asks those who signed in before this existed.

### Channels

The TV feed has no pictures of channels, and for music it gives the artist instead of the channel. `ChannelBook` therefore asks about up to 48 videos together: `watch_videos` makes a temporary list of them, and that list tells the real channel, its picture and its tick in about 1.5 seconds. Asking video by video took over a minute and risked a refusal.

**Hidden channels** are kept on the device and told to YouTube, so other devices with the same account follow. They are also left out of Shorts, whose channels are looked up the same way.

## Downloads

- `Downloads` in `shared` keeps the list for both apps. Android saves to `Movies/Youthoob+` and `Music/Youthoob+`, and `DownloadService` keeps the app alive meanwhile.
- Playlists of saved videos are in `downloads.json` too. They hold video IDs only, so deleting a playlist keeps its videos.
- `VideoDownloader` saves the picture and the sound in pieces of 4 MB, one download at a time. After a refusal it gets new links and goes on from the same place.
- `Mp4Joiner` puts both into one MP4 file without changing their quality. Windows' own player can open it.
- Files go to `Videos\Youthoob+`. Livestreams cannot be saved, and only formats that fit in an MP4 file are offered.

## Notifications

Every 15 minutes while signed in, the app loads the Subscriptions feed and compares it with the videos it has seen (`Uploads`). Only videos from about the last day count as new, because following a channel brings in its old videos. They appear under the bell and as a Windows message. With "Keep running when closed" on, closing the window leaves the app next to the clock.

## Decisions

| Decision | Why |
|---|---|
| mpv as the player | Plays every format YouTube uses, with hardware decoding |
| Ask for 4 MB at a time | YouTube slows down requests for a whole video |
| The original language first | YouTube names a track "hi.4" when it is the original and "en.3" or "en.10" when it is dubbed. Its default is the language it expects the viewer to want. YouTube's own player gets the original from `ORIGINAL_SOUND`, once for each video. Where YouTube gives only an HLS stream, the languages are read from its playlist (`hlsAudio`). |
| Own handling of taps on the phone's player (`VideoTaps.kt`) | Android's double tap allows 0.3 s and a still finger, and the gesture that makes the video small takes fingers that slide. |
| Only one quality in the HLS playlist | mpv otherwise opens every quality. Livestreams also failed to start with sound and picture opened separately. |
| The app handles all keys and mouse input, not mpv | Works the same in and out of full screen, whichever part has the focus |
| Full screen removes the window's frame through Windows itself | Compose's own full-screen mode ends when the controls open their window |
| Menus open in their own windows | The video is a native window that would cover them |
| The player's settings are part of the window with the controls, which covers the whole video | A window of its own took 190 to 280 ms to open, and its opening animation changed the size of that window for every picture |
| All other menus only fade in (`DropdownMenu`) | The same: Material's menu grows, and each step changed the size of its window |
| Those windows get a background that is almost, but not fully, see-through (`PopupMouse`) | Windows lets the mouse through fully see-through windows, so the page below reacted instead of the menu |
| Rows and cards use `hovers` and `clickableRow` (`HoverLight.kt`) instead of Compose's own hovering | Compose sometimes sends no "enter" or "exit" when the mouse goes straight to a neighbour. Over the video, which another program draws, no events come at all, so `HoverWatch` also looks where the mouse is. |
| `-XX:TieredStopAtLevel=1` | Java gets fast sooner, so the first scroll after opening has fewer long stalls |
| Never draw Compose on a second thread, not even off-screen | A trial that warmed up the drawing code this way locked up the whole app |
| Home shows only the row "Recommended" of YouTube's TV home. The other rows are topic buttons. | The other rows are about one subject each, often from channels the user does not know, so mixing them in did not feel like their own feed |
| Channel pictures are kept in `channels.json` (`ChannelBook`). They come from the list of subscriptions and from pages that contain them. Only for other channels does the app ask, once per channel, one after the other, and not while YouTube refuses. | The TV feed does not contain them. Asking once per card added to the requests that got the connection refused on 26 December 2026. |
| Thumbnails load at 1280 x 720 (`hq720.jpg`) and are shrunk by `SharpDecoder` | The feed names pictures 320 wide, and Coil's own decoder leaves out pixels, which looks speckled |
| Pictures are decoded 3 at a time | Leaves the processor free while scrolling |
| The app runs once during packaging | Saves its loaded classes, so it opens faster |

## When YouTube refuses

YouTube sometimes refuses an internet connection for a while ("Sign in to confirm you're not a bot"). The app does not try to get around that check. It does this instead:

- **Fewer requests:** at most 20 videos in 5 minutes are prepared before a click, and none during a refusal. Links are used again for 3 hours (10 minutes for livestreams), also after a change of quality.
- **Rest:** after a refusal, `Rest` leaves that source alone for 5 minutes, then 10, 20, 40, and 60. The main source and the backups rest separately.
- **YouTube's own player:** `OfficialPlayer` shows YouTube's public player for other sites, in the Edge component of Windows (through the SWT library). It takes over when no source can open a video that does exist, and its ads stay. `PlayerController` passes its state on, so watch reporting, autoplay, and the mini player go on working. The sound tools, clips, sponsor skipping, and speeds above 2x do not work in it.
- **The same visitor:** the app keeps the number that YouTube gave it (`visitor.json`) for up to 60 days and across starts, as a browser does. It used to ask for a new one at every start and every 6 hours, which looks like many unknown visitors. A refusal ends the number.
- **Signed in there:** `WebAccount` opens Google's own page in a window, which shows whose page it is. With that sign-in, `OfficialPlayer` opens the video's page on youtube.com and lets its player fill the window, because YouTube plays there what it refuses to unknown visitors. The session stays in the web component (`official-player` in the app's data) and is never read or copied: Google ties it to that browser. YouTube's page says itself whether the session still holds. The web component is loaded only when it is needed.
- **Not allowed there:** some owners only allow youtube.com. The app then offers to open the video in the browser.
- **Broken links during a video** are renewed once before that.
- **The TV sign-in** only affects the feed, account buttons, and history. The ad-free player always loads videos without an account, to protect it.

**Start on Windows:** Java can load classes from a prepared file, but only accepts it for the exact folder it was made in, so a file made with the installer is refused on every other computer. `QuickStart` makes it on the user's own computer: 30 seconds after the first start of a version, a hidden copy of the app with low priority starts once and writes `app.jsa` for the next starts.

**Video picture on Android:** `VideoPicture` is a `SurfaceView`, which the phone shows without drawing the app again for every picture. A `TextureView` showed 41 to 46 of 60 pictures a second on the test phone, and this one all 60. Previews on Home still use a `TextureView`.

**Splash:** something shows before the app has loaded, and `Splash` (shared) goes on from exactly that picture, while the first page loads below it. On Windows, Java shows `splash.png` (about 0.4 s after the click, when the window takes 4 s or more). On Android it is the background of the window, or the system's own splash from Android 12 on. A link opens without it. The mark stands still until the first pictures of the app come quickly, because movement would stutter before that, and everything that the animation needs is drawn all but invisibly meanwhile. Touches and clicks go through to the page.

`AppUpdates` (shared) looks for a newer version of the app twice a day among the GitHub releases. A release counts only if it has a file for this kind of device (`.exe` or `.apk`), so a release needs that ending and a tag such as `v1.2.0`. The download goes on where it stopped, and is used only if GitHub's checksum fits.

- **Windows:** `update.cmd` waits until the app has closed, runs the installer, and opens the new version.
- **Android:** Android's own installer asks the user. It refuses a file that is signed with another key, so every release must use the same one, and a higher version.

`BackupUpdater` looks for a new yt-dlp on GitHub once a day. It puts it next to the app's data, and uses it only if its checksum is right and it starts.

The installer contains mpv, yt-dlp and Deno (`packTools` in `desktop/build.gradle.kts`), so nobody has to install them. It installs for one user, without an administrator.

To see all this without a real refusal, start the app with the environment variable `YOUTHOOB_TEST_REFUSAL` set.

## Data on this computer

Everything is in `%APPDATA%\Youthoob`:
- `account.bin`: the Google sign-in, encrypted. Deleted when signing out.
- `comments.bin`: the key and sign-in for comments, encrypted. Deleted by Disconnect in the comment setup.
- `settings.properties`: all settings
- `downloads.json` and `thumbnails`: the list of saved videos and their pictures. The videos are in `Videos\Youthoob+`.
- `uploads.json`: videos already seen in Subscriptions, and the notifications. Deleted when signing out.
- `player-version.txt`: the version number of YouTube's player script
- `backup-check.txt`: its date is the last look for a new yt-dlp
- `yt-dlp/`: a newer yt-dlp than the one in the app, if there is one
- `official-player`: the cookies and cache of YouTube's own player
- `app.log`: start times and errors, without links, titles, or searches
- `player.log`, `current.m3u8`, and `current.vtt`: details of the last video played, **including its links**. Each is replaced by a later video.

## When YouTube changes something

1. Run `prototype probe` to see which of the 20 test videos fail.
2. Update NewPipeExtractor in `core/build.gradle.kts`, or update yt-dlp.
3. Run the tests and the probe again, then package the app.

## Keeping picture, sound and page together

Measured on the development laptop (Ryzen 5 PRO 2500U), December 2026.

- **Two decoders.** `dxva2-copy` starts a video 0.4 s sooner but manages only about 100 pictures per second at 1080p. `d3d11va` manages 250. At 4x a 60 fps video needs 240, and the picture fell up to 4.6 s behind the sound. `SyncKeeper` starts with the first one and changes to the second when the speed needs it or the picture falls behind. The picture stands still for under a second then.
- **Exact jumps** (`--hr-seek=yes`). The quick kind landed up to 3.8 s off, and the sound started up to 1.8 s after the picture. Exact jumps show the new picture up to about a second later in the worst case.
- **While the page scrolls, the page draws the video itself.** The video and the page are two native windows, and Windows never moves both in exactly the same moment, which showed as white or black strips. Before the page moves, `PlayerController.lift` puts the real player into a helper window outside the screen (`ChildWindow`), and `takeStill` photographs it there about 30 times per second (`WindowCamera`). 140 ms after the last movement, `land` brings the real player back. The sound is not touched.
    - The helper window is needed because Windows photographs what is on the screen. Behind the page, the player would give pictures of the page.
    - When the player sticks out above the app, the photo starts at the edge of the app instead of the player (`WindowPicture.skipped`).
    - Every way of scrolling needs this. Dragging the scrollbar is many small jumps that Compose never reports as scrolling, so `CarriedScrollbar` lifts the video itself and lets the page wait for it.
- **The menu and the mini player use the same trick.** The menu (`MenuDrawer`) is part of the page, and the page draws the video under it. A window of its own took over 0.1 s to appear, in which most of the movement was lost. Its icons and words are drawn once, almost invisibly, before it moves. Only when the video cannot be lifted does it get its own window. `MiniPlayer` lifts the video while it is dragged (`MiniDrag`).
- **The video's controls stay open** and are only not drawn while they are away. Opening their window took about 0.55 s, and now they appear in about 0.2 s. Waiting outside the screen does not work: Compose moves a popup back inside, to the top left corner. They keep still while the page scrolls, and are opened again when the size of the window changes. Comments and suggestions are built a few per frame.
- **Previews on Home** (`PreviewSession`) have their buttons and their line in a popup above the video. The video, the popup and the card below each see the mouse leave when it goes to another of them, so the app looks 20 times per second where the mouse is. Subtitles are only loaded once CC is on.
- **In full screen the window does not count as maximized** (`BorderlessWindow`). Otherwise Windows does not maximize it anew afterwards, and Java misses its new size: the video sat too high by the height of the title bar, and the end of the page was cut off.
- **The title bar keeps its color when a menu opens** (`SteadyTitleBar`). A menu is a window of its own, so Windows painted the title bar as inactive for a moment.
- Turning off `skiko.vsync.enabled` is no way out: the page then stopped reacting to the wheel.

## The looks

Chosen in Settings under "Look"; YouTube's look stays the default. `Skin.kt` in `shared` serves Glass, Aurora, Paper and Cinema in both apps.

- **`LocalSkin` is null in YouTube's look.** Each screen asks for it and otherwise draws exactly what it drew before. `LooksTest` draws ten pages in each look into `desktop/build/looks`, so that pictures from before and after a change can be compared.
- **A `Skin` knows** its colors, shapes, background, and what surrounds a pane: a thin edge (Glass), a glow (Aurora), a shadow (Paper) or nothing (Cinema). Only YouTube's look and Glass follow the chosen theme. Paper is always bright, Aurora and Cinema always dark. The accent is the look's own until the user picks one.
- **The background** is one small picture with soft lights, stretched over the page. `coverBackground` draws the part of it that belongs to a place, for headers that stay while the page moves below them.
- **Panes on the page** (cards, details, settings) blur nothing, so scrolling costs little.
- **Glass** is plain black in the dark themes until a color is picked, which then glows softly behind the page. Videos have no panes. Buttons, the search box, the topics (one strip) and the bars are panes of glass with light falling across them. The page of a video glows in the colors of the video, which a switch in Settings turns off. Plain black has a circle of its own in Settings, apart from blue, with white buttons and YouTube's red for the progress of a video.
- **Floating panes** exist in Glass only (the side menu, the drawer, the mini player, the phone's buttons). They blur the page below them. `keptFor` keeps the page as a layer for that. A pane must not be inside the page it blurs.
- **Glass effects:** Full blurs, Lite uses a nearly solid pane instead. Auto blurs on Windows if the graphics chip draws the app, and on phones with Android 12 or newer and 6 GB of memory. Android cannot blur before version 12, so those phones always show Lite.
- **Aurora's lights** drift around once in 26 seconds on devices that are strong enough, and rest while a video plays or the window is not in use. "Moving" lets them move on every device, except on the page of a video.
- **Paper** has three text sizes, which change the font scale for the whole app.
- **Cinema** starts Home with one large picture and has three picture sizes. On Windows the page names are in the top bar instead of a side menu, and videos open in theater mode.
- Menus and lists that open in a window of their own cannot see the page, so they are solid in the same color.
- The player's controls and full screen are the same in every look.

## Not solved yet

- Comments, new playlists, "Not interested" and "Don't recommend channel" through the website sign-in: the reading side works with a real account, the writing side is tested only against stand-ins
- Google's own service (`CommentAccount`, with its one-time setup) is only used where the app has no website

## Sizes of the Home page

Measured on youtube.com in the dark theme, signed out, in a window 1216 wide.

| Part | Size |
|---|---|
| Top bar | 56 high |
| Narrow menu | 72 wide, entries 48 x 40 |
| Topic buttons | 32 high, 12 apart, radius 8 |
| Video cards | 16 apart, 24 at the sides, 36 below, picture radius 12 |
| Card under the mouse | Lit in the picture's main color at 17%, with the lines below the title in the same hue. Fitted to YouTube's own choice for 181 videos (`PictureColor`), 12 beyond its edges, radius 16 |
| Shorts | 2:3, radius 8 |
| Account menu | 300 wide, `#282828`, radius 12, entries 40 high, 10% white under the mouse |
| Search list | `#212121`, radius 12, 10% white under the mouse |
