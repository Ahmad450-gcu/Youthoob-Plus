# M0: Windows playback results

Date: 2026-12-25. Status: **Windows passes the M0 gate. Android is not yet tested, so M0 is still open.**

## Result

All 20 test videos played on screen, ad-free, at 1080p or the best quality offered. The list is in `prototype/src/main/resources/test-videos.txt`.

For each video, the test loaded it, watched 2 seconds, jumped to the middle (except livestreams), and watched 2 more. It checked that the picture moved, sound was present, and sound and picture stayed in sync. One captured frame per video was checked by eye.

| Measure (final run) | Result | PRD target |
|---|---|---|
| Videos passing | 20 of 20 | 19 of 20 |
| Click to playing, median | 4.2 s | 3 s for 9 in 10 videos: **missed** |
| Click to playing, range | 3.1 to 9.3 s | |
| Seek, median | 1.1 s | none set |
| Seek, slowest | 5.9 s | none set |
| Buffering during playback | None | none set |

The previous full run passed 18 of 20. Both failures were at the seek step, before the request-size fix in finding 1.

## Findings that shape the app

1. **Request video in small pieces.** YouTube throttles open-ended requests. On the same links, 4 MB pieces were about 3 to 38 times faster.
2. **About one load in five gives refused links.** In 42 loads, 9 returned HTTP 403 past the start of the stream. It varies by load, not by video. Waiting 12 seconds or changing quality did not help. HLS from the same load worked 9 of 9 times; reloading worked 8 of 9. `StreamResolver` checks for this and switches to HLS.
3. **Give the player a one-quality HLS playlist.** Separate audio and video playlists stopped livestreams from starting. YouTube's full playlist took about twice as long to open.
4. **HLS starts slower.** It took 7 to 9 seconds in three of the four HLS cases in the final run.
5. **Kids' videos need a fallback.** NewPipe Extractor 0.27.2 failed on both kids' videos tried. yt-dlp works on Windows but takes about 9 seconds to start. On Android, `KidsLoader` in `core` does it.
6. **Use YouTube's quality label, not pixel height.** They differ for vertical and ultra-wide videos.

## Not tested

- Long viewing: links expire after some hours, and only about 4 seconds of each video was watched
- Quality above 1080p, changing quality, and subtitles
- The reload used when both direct links and HLS fail
- The 4K HDR 60 fps video dropped 107 frames at 1080p around a slow seek; longer playback needs checking

## Run it again

Build with `gradlew :prototype:installDist`, then:

- `prototype play [<videoId>...]`: plays on screen; frames are saved in `build/playback/sheet.png`
- `prototype probe [<videoId>...]`: checks streams without a player
- `prototype refusals <videoId>...`: measures refused links and recovery

Set `YOUADS_MPV` to the mpv program, and `YOUADS_YTDLP` to the yt-dlp command with parts separated by `;`.

## On an Android phone

Tested on 27 December 2026 with the release build on an OPPO CPH2239 (Android 11, 4 GB of memory). Each video was opened once and watched for about 2 seconds, without seeking.

| Measure | Result |
|---|---|
| Videos playing | 19 of 20. The other, a news livestream, has been made private |
| Tap to first picture, median | 1.7 s |
| Tap to first picture, range | 0.9 to 5.0 s |
| Home while scrolling, 95 of 100 frames within | 15 to 20 ms |
