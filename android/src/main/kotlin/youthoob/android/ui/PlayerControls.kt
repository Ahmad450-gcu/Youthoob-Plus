package youthoob.android.ui

import kotlinx.coroutines.launch
import kotlinx.coroutines.Job
import androidx.compose.runtime.rememberCoroutineScope
import youthoob.shared.videoTaps
import youthoob.shared.LocalSkin
import youthoob.shared.glassOverVideo
import youthoob.shared.drawReplayed
import youthoob.shared.SleepTimer
import androidx.compose.ui.platform.ViewConfiguration
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.runtime.CompositionLocalProvider
import youthoob.core.Transcript
import android.view.SurfaceView
import android.view.TextureView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.CloseFullscreen
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.outlined.ClosedCaption
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.delay
import youthoob.android.AppState
import youthoob.android.Watch
import youthoob.android.player.PhonePlayer
import youthoob.core.formatDuration
import youthoob.shared.EqualizerPanel

/**
 * Where the video is drawn. The phone shows it by itself, behind a hole in the app. Drawing it as a part of the app
 * would mean redrawing the whole screen for every picture, which slow phones cannot do 60 times a second.
 */
@Composable
fun VideoPicture(player: PhonePlayer, modifier: Modifier = Modifier) {
    Box(modifier.background(Color.Black), Alignment.Center) {
        // Without the clip, the hole would be as large as the screen.
        AndroidView({ SurfaceView(it).also(player::showOn) }, Modifier.aspectRatio(player.shape).clipToBounds(), onRelease = player::hideFrom)
    }
}

/** For a small preview inside a moving list, where it has to fade and scroll exactly with its card. */
@Composable
fun PreviewPicture(player: PhonePlayer, modifier: Modifier = Modifier) {
    Box(modifier.background(Color.Black), Alignment.Center) {
        AndroidView({ TextureView(it).also(player::showOn) }, Modifier.aspectRatio(player.shape), onRelease = player::hideFrom)
    }
}

/** The buttons over the video, and what touches on it do. */
@Composable
fun PlayerControls(watch: Watch, state: AppState) {
    val player = state.player
    var shown by remember(watch) { mutableStateOf(false) }
    var touches by remember { mutableIntStateOf(0) }
    var sheet by remember { mutableStateOf(false) }
    var jump by remember { mutableIntStateOf(0) }
    var fast by remember { mutableStateOf(false) }
    val live = watch.stream?.details?.isLive == true

    LaunchedEffect(shown, player.playing, touches) {
        if (shown && player.playing) {
            delay(3_000)
            shown = false
        }
    }
    LaunchedEffect(jump, touches) {
        if (jump != 0) {
            delay(700)
            jump = 0
        }
    }
    // Waits a moment, so that the buttons do not flash up between two taps.
    val scope = rememberCoroutineScope()
    var turning by remember(watch) { mutableStateOf<Job?>(null) }
    var before by remember(watch) { mutableStateOf(false) }
    var usualSpeed by remember { mutableFloatStateOf(1f) }
    Box(Modifier.fillMaxSize().videoTaps(watch, onTap = {
        turning?.cancel()
        before = shown
        turning = scope.launch {
            delay(220)
            shown = !before
        }
    }, onSkip = { forward ->
        turning?.cancel()
        if (turning != null) shown = before
        turning = null
        if (!live && watch.stream != null) {
            val step = if (forward) 10 else -10
            jump = if (jump * step > 0) jump + step else step
            touches++
            player.seekTo(player.engine.currentPosition + step * 1000)
        }
    }, onHold = { on ->
        if (on) usualSpeed = player.speed
        player.changeSpeed(if (on) 2f else usualSpeed)
        fast = on
    })) {
        Subtitles(watch, state, if (shown) 56 else 14)
        if (jump != 0) Text(
            if (jump > 0) "+$jump seconds" else "−${-jump} seconds",
            Modifier.align(if (jump > 0) Alignment.CenterEnd else Alignment.CenterStart).padding(32.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.6f)).padding(horizontal = 14.dp, vertical = 8.dp),
            color = Color.White, style = MaterialTheme.typography.labelLarge,
        )
        if (fast) DoubleSpeed(Modifier.align(Alignment.TopCenter))
        val loading = watch.error == null && (watch.stream == null || player.waiting)
        AnimatedVisibility(shown || player.ended || watch.error != null, enter = fadeIn(), exit = fadeOut()) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.5f))) {
                Row(Modifier.fillMaxWidth().padding(4.dp)) {
                    Control(Icons.Default.KeyboardArrowDown, "Smaller") { if (state.fullscreen) state.fullscreen = false else state.makeSmall() }
                    Spacer(Modifier.weight(1f))
                    val captions = state.settings.current.subtitles
                    Control(if (captions) Icons.Default.ClosedCaption else Icons.Outlined.ClosedCaption, "Subtitles") { state.switchSubtitles(!captions) }
                    Control(Icons.Default.Settings, "Settings") { sheet = true }
                }
                val error = watch.error
                if (error != null) Column(Modifier.align(Alignment.Center).padding(horizontal = 40.dp), Arrangement.spacedBy(10.dp), Alignment.CenterHorizontally) {
                    Text(error, color = Color.White, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
                    if (watch.refused && !state.websiteSignedIn) PillButton("Sign in and play", { state.fullscreen = false; state.go(youthoob.android.Page.Website()) }, strong = true)
                    PillButton("Try again", state::tryAgain)
                } else Row(Modifier.align(Alignment.Center), Arrangement.spacedBy(36.dp), Alignment.CenterVertically) {
                    Round(Icons.Default.SkipPrevious, "Previous", 44) { state.previous() }
                    if (loading) Spacer(Modifier.size(60.dp))
                    else Round(if (player.ended) Icons.Default.Replay else if (player.playing) Icons.Default.Pause else Icons.Default.PlayArrow, if (player.playing) "Pause" else "Play", 60) {
                        touches++
                        player.toggle()
                    }
                    Round(Icons.Default.SkipNext, "Next", 44) { state.next() }
                }
                if (watch.stream != null) Row(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = if (state.fullscreen) 24.dp else 8.dp).padding(bottom = if (state.fullscreen) 44.dp else 14.dp),
                    Arrangement.SpaceBetween, Alignment.CenterVertically,
                ) {
                    Text(
                        if (live) "LIVE" else "${formatDuration(player.position / 1000)} / ${formatDuration(player.duration / 1000)}",
                        Modifier.clip(CircleShape).background(OnVideo).glassOverVideo().padding(horizontal = 10.dp, vertical = 5.dp), Color.White, style = MaterialTheme.typography.labelLarge,
                    )
                    Box(Modifier.size(40.dp).clip(CircleShape).background(OnVideo).glassOverVideo().clickable { state.fullscreen = !state.fullscreen }, Alignment.Center) {
                        // YouTube's arrows point the other way.
                        Icon(if (state.fullscreen) Icons.Default.CloseFullscreen else Icons.Default.OpenInFull, "Full screen", Modifier.size(20.dp).graphicsLayer { scaleX = -1f }, tint = Color.White)
                    }
                }
            }
        }
        // On the edge of the video, where a thin line stays when the buttons are gone.
        if (watch.stream != null && !live && watch.error == null && (shown || player.ended || !state.fullscreen)) Timeline(
            player, Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = if (state.fullscreen) 24.dp else 0.dp).padding(bottom = if (state.fullscreen) 24.dp else 0.dp),
            active = shown || player.ended, replayed = watch.page?.replayed.orEmpty(),
        ) { touches++ }
        if (loading) CircularProgressIndicator(Modifier.align(Alignment.Center).size(44.dp), color = Color.White, strokeWidth = 3.dp)
    }
    if (sheet) PlayerSheet(watch, state) { sheet = false }
}

/** Inside it, a finger must rest for one second before it counts as held. The phone's own time is about half a second. */
@Composable
fun SlowHold(content: @Composable () -> Unit) {
    val usual = LocalViewConfiguration.current
    val slow = remember(usual) { object : ViewConfiguration by usual { override val longPressTimeoutMillis = 1_000L } }
    CompositionLocalProvider(LocalViewConfiguration provides slow, content = content)
}

/** Shown while a finger rests on the video. */
@Composable
fun DoubleSpeed(modifier: Modifier) = Text(
    "2x speed", modifier.padding(12.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.6f)).padding(horizontal = 12.dp, vertical = 5.dp), color = Color.White, style = MaterialTheme.typography.labelMedium,
)

private val OnVideo = Color.Black.copy(alpha = 0.45f)

@Composable
private fun Control(icon: ImageVector, name: String, onClick: () -> Unit) = IconButton(onClick, Modifier.size(44.dp)) { Icon(icon, name, tint = Color.White) }

@Composable
private fun Round(icon: ImageVector, name: String, size: Int, onClick: () -> Unit) =
    Box(Modifier.size(size.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.35f)).glassOverVideo().clickable(onClick = onClick), Alignment.Center) { Icon(icon, name, Modifier.size((size * 0.62f).dp), tint = Color.White) }

/** With [inside], nothing hangs below the picture, and the dot only shows while it is touched. */
@Composable
fun Timeline(player: PhonePlayer, modifier: Modifier = Modifier, active: Boolean = true, inside: Boolean = false, replayed: List<Float> = emptyList(), onTouch: () -> Unit) {
    var wanted by remember { mutableFloatStateOf(-1f) }
    val touched by rememberUpdatedState(onTouch)
    val red = LocalSkin.current?.accentOverVideo ?: MaterialTheme.colorScheme.primary
    Box(modifier) {
        if (wanted >= 0) Text(
            formatDuration((wanted * player.duration / 1000).toLong()),
            Modifier.align(Alignment.TopCenter).offset(y = if (replayed.isEmpty()) (-18).dp else (-50).dp).clip(RoundedCornerShape(4.dp)).background(Color.Black.copy(alpha = 0.8f)).padding(horizontal = 6.dp, vertical = 2.dp),
            color = Color.White, style = MaterialTheme.typography.labelMedium,
        )
        Canvas(Modifier.fillMaxWidth().height(if (inside) 32.dp else 24.dp).pointerInput(player, active) {
            if (!active) return@pointerInput
            awaitEachGesture {
                val down = awaitFirstDown()
                down.consume()
                wanted = (down.position.x / size.width).coerceIn(0f, 1f)
                touched()
                val done = horizontalDrag(down.id) {
                    it.consume()
                    wanted = (it.position.x / size.width).coerceIn(0f, 1f)
                    touched()
                }
                // Not when the finger scrolled the list instead.
                if (done) player.seekTo((wanted * player.duration).toLong())
                wanted = -1f
            }
        }) {
            val length = player.duration.toFloat().coerceAtLeast(1f)
            val seen = if (wanted >= 0) wanted else (player.position / length).coerceIn(0f, 1f)
            val thick = (if (wanted >= 0) 5.dp else if (active && !inside) 3.dp else 2.dp).toPx()
            val y = size.height - if (inside && wanted >= 0) 9.dp.toPx() else thick / 2
            fun bar(part: Float, color: Color) = drawRect(color, Offset(0f, y - thick / 2), Size(size.width * part, thick))
            if (wanted >= 0) drawReplayed(replayed, y, 40.dp.toPx())
            bar(1f, Color.White.copy(alpha = 0.3f))
            bar((player.buffered / length).coerceIn(0f, 1f), Color.White.copy(alpha = 0.45f))
            bar(seen, red)
            // Half of it hangs below the video.
            if (active && !inside || wanted >= 0) drawCircle(red, (if (wanted >= 0) 9.dp else 6.dp).toPx(), Offset(size.width * seen, y))
        }
    }
}

@Composable
private fun Subtitles(watch: Watch, state: AppState, bottom: Int) {
    val transcript = watch.transcript?.takeIf { state.settings.current.subtitles } ?: return
    SubtitleLine(transcript, state.player.position / 1000.0, bottom, state.fullscreen)
}

@Composable
fun SubtitleLine(transcript: Transcript, now: Double, bottom: Int, large: Boolean = false) {
    val line = transcript.lines.getOrNull(transcript.lineAt(now))?.takeIf { now - it.seconds < 8 } ?: return
    Box(Modifier.fillMaxSize().padding(bottom = bottom.dp, start = 24.dp, end = 24.dp), Alignment.BottomCenter) {
        Text(line.text, Modifier.clip(RoundedCornerShape(4.dp)).background(Color.Black.copy(alpha = 0.75f)).padding(horizontal = 8.dp, vertical = 3.dp), color = Color.White, fontSize = if (large) 20.sp else 15.sp, lineHeight = if (large) 26.sp else 20.sp, textAlign = TextAlign.Center)
    }
}

private val Speeds = listOf(0.25f, 0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f, 2.5f, 3f, 3.5f, 4f)

fun speedName(speed: Float) = if (speed % 1 == 0f) "${speed.toInt()}x" else "${"%.2f".format(java.util.Locale.US, speed).trimEnd('0')}x"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlayerSheet(watch: Watch, state: AppState, onClose: () -> Unit) {
    val player = state.player
    var loops by remember { mutableStateOf(player.engine.repeatMode != androidx.media3.common.Player.REPEAT_MODE_OFF) }
    ModalBottomSheet(onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 32.dp), Arrangement.spacedBy(12.dp)) {
            Text("Speed: ${speedName(player.speed)}", style = MaterialTheme.typography.titleMedium)
            Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) { for (speed in Speeds) Chip(speedName(speed), player.speed == speed) { player.changeSpeed(speed) } }
            Slider(player.speed, { player.changeSpeed((it * 20).toInt() / 20f) }, valueRange = 0.25f..4f)
            Text("Quality: ${watch.stream?.quality?.let { "${it}p" } ?: "…"}", style = MaterialTheme.typography.titleMedium)
            Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                val chosen = state.settings.current.quality
                Chip("Auto", chosen == 0) { state.changeQuality(0) }
                val offered = watch.stream?.details?.video.orEmpty().map { it.quality }.filter { it > 0 }.distinct().ifEmpty { listOf(1080, 720, 480, 360, 144) }
                for (quality in offered) Chip("${quality}p", chosen == quality) { state.changeQuality(quality) }
            }
            val languages = watch.stream?.details?.languages.orEmpty()
            if (languages.isNotEmpty()) {
                val spoken = watch.stream?.details?.language
                Text("Audio track: $spoken", style = MaterialTheme.typography.titleMedium)
                Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) { for (track in languages) Chip(track.title.orEmpty(), track.title == spoken) { state.changeLanguage(track.title.orEmpty()) } }
            }
            Text("Sleep timer: ${state.sleep.state()}", style = MaterialTheme.typography.titleMedium)
            Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) { for (choice in SleepTimer.Choices) Chip(SleepTimer.nameOf(choice), state.sleep.choice == choice) { state.sleep.set(choice) } }
            Text("Louder", style = MaterialTheme.typography.titleMedium)
            Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) { for (more in listOf(0, 25, 50, 100, 200)) Chip("${100 + more}%", player.boost == more) { player.boost(more) } }
            Text("Equalizer", style = MaterialTheme.typography.titleMedium)
            EqualizerPanel(state.settings.current.bands, state::changeBands) { name, chosen, choose -> Chip(name, chosen, onClick = choose) }
            if (watch.stream?.details?.isLive == false) Row(Modifier.fillMaxWidth().clickable {
                onClose()
                state.chooseSection(watch)
            }.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) { Text("Repeat a part or save a clip", style = MaterialTheme.typography.titleMedium) }
            Switched("Skip silence", player.skipsSilence, player::skipSilence)
            Switched("Play in background (sound only)", state.settings.current.soundOnlyOutside) { on -> state.settings.update { it.copy(soundOnlyOutside = on, playInBackground = it.playInBackground || on) } }
            Switched("Repeat this video", loops) {
                loops = it
                player.repeats(it)
            }
        }
    }
}

@Composable
private fun Switched(name: String, on: Boolean, onChange: (Boolean) -> Unit) = Row(Modifier.fillMaxWidth().clickable { onChange(!on) }, verticalAlignment = Alignment.CenterVertically) {
    Text(name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
    Switch(on, onChange)
}
