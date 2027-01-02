package youthoob.desktop

import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.RemoveCircleOutline
import androidx.compose.material.icons.automirrored.outlined.PlaylistAdd
import youthoob.shared.skinEdge
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.clickable
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.PlaylistPlay
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.NotInterested
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.WatchLater
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import kotlinx.coroutines.delay
import youthoob.core.PlaylistSummary
import youthoob.core.Subtitles
import youthoob.core.VideoSummary

/** The three dots on a video. [onRemove] takes it out of the list it is in. */
@Composable
fun VideoMenu(video: VideoSummary, state: AppState, onRemove: (() -> Unit)? = null) {
    var open by remember { mutableStateOf(false) }
    Box {
        // Not Material's button, which costs several times as much to set up. There is one of these on every video.
        Box(Modifier.requiredSize(40.dp).clip(CircleShape).clickable(role = Role.Button) { open = true }, Alignment.Center) { Icon(Icons.Default.MoreVert, "More actions") }
        if (open) DropdownMenu(true, { open = false }, shape = RoundedCornerShape(12.dp)) {
            @Composable
            fun entry(text: String, icon: ImageVector, action: () -> Unit) = MenuEntry(text, icon) {
                open = false
                action()
            }
            if (!video.isShort && !video.isLive) {
                entry("Play next in queue", Icons.AutoMirrored.Outlined.PlaylistPlay) { state.addToQueue(video, next = true) }
                entry("Play last in queue", Icons.AutoMirrored.Outlined.PlaylistAdd) { state.addToQueue(video) }
            }
            entry("Save to Watch later", Icons.Outlined.WatchLater) { state.saveForLater(video) }
            entry("Save to playlist", Icons.Outlined.BookmarkBorder) { state.chooseSaving(video.id) }
            if (!video.isLive) entry("Download", Icons.Outlined.Download) { state.downloadLater(video) }
            entry("Share", Icons.Outlined.Share) { state.copyLink(video.id) }
            if (onRemove != null) entry("Remove from this list", Icons.Outlined.Delete, onRemove)
            HorizontalDivider(Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)
            if (video.dismissKey != null) entry("Not interested", Icons.Outlined.NotInterested) { state.notInterested(video) }
            if (video.channel.isNotBlank() && onRemove == null) entry("Don't recommend channel", Icons.Outlined.RemoveCircleOutline) { state.hideChannel(video) }
            entry("Report on YouTube", Icons.Outlined.Flag) { state.report(video.id) }
        }
    }
}

@Composable
fun MenuEntry(text: String, icon: ImageVector, onClick: () -> Unit) =
    MenuEntry(text, onClick, Modifier.widthIn(min = 216.dp), { Icon(icon, null) })

/** One line of a menu, with the sizes of youtube.com. */
@Composable
fun MenuEntry(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: @Composable () -> Unit, after: @Composable () -> Unit = {}) = Row(
    modifier.fillMaxWidth().height(40.dp)
        .clickableRow(role = Role.Button, onClick = onClick).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically,
) {
    Box(Modifier.size(24.dp)) { icon() }
    Text(text, Modifier.padding(horizontal = 16.dp).weight(1f), style = MaterialTheme.typography.bodyMedium, maxLines = 1)
    after()
}

/** Everything that opens on top of whichever screen is showing. */
@Composable
fun Dialogs(state: AppState) {
    state.saving?.let { SaveDialog(it, state) }
    if (state.showsShortcuts) ShortcutsDialog { state.showsShortcuts = false }
    val message = state.message ?: return
    LaunchedEffect(message) {
        delay(if (message.file != null) 9_000 else 3_500)
        if (state.message === message) state.message = null
    }
    Popup(Alignment.BottomStart, properties = PopupProperties(focusable = false)) {
        val colors = MaterialTheme.colorScheme
        Row(
            Modifier.padding(24.dp).widthIn(min = 260.dp, max = 460.dp).background(colors.onBackground, RoundedCornerShape(8.dp)).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(message.text, Modifier.padding(vertical = 14.dp).weight(1f, fill = false), color = colors.background, style = MaterialTheme.typography.bodyMedium)
            message.file?.let { file ->
                Spacer(Modifier.width(16.dp))
                TextButton({ state.toast = if (copyFile(file)) "Copied. Paste it into a chat with Ctrl + V." else "The file could not be copied" }) { Text("Copy", color = colors.background, fontWeight = FontWeight.Bold) }
                TextButton({ showInFolder(file) }) { Text("Show", color = colors.background, fontWeight = FontWeight.Bold) }
            }
        }
    }
}

/** A window in the middle of the app that can be wider than those of [Dialog], which stop at 580 dp. */
@Composable
internal fun WideDialog(onClose: () -> Unit, content: @Composable () -> Unit) {
    val size = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.toSize().toDpSize() }
    Popup(TopLeft, onClose, PopupProperties(focusable = true)) {
        Box(Modifier.size(size).background(Color.Black.copy(alpha = 0.6f)).clickable(remember { MutableInteractionSource() }, indication = null, onClick = onClose), Alignment.Center) {
            Box(Modifier.clickable(remember { MutableInteractionSource() }, indication = null) {}) {
                CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface, content)
            }
        }
    }
}

private val TopLeft = object : PopupPositionProvider {
    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize) = IntOffset.Zero
}

@Composable
internal fun Card(title: String, onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) = Dialog(onDismissRequest = onClose, properties = DialogProperties()) {
    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
        Column(Modifier.background(MaterialTheme.colorScheme.surfaceContainer, RoundedCornerShape(12.dp)).skinEdge(RoundedCornerShape(12.dp)).padding(24.dp)) {
            Text(title, Modifier.padding(bottom = 16.dp), style = MaterialTheme.typography.titleLarge)
            content()
        }
    }
}

@Composable
private fun SaveDialog(choice: SaveChoice, state: AppState) = Card("Save to...", { state.saving = null }) {
    val playlists = choice.playlists
    val error = choice.error
    when {
        error != null -> Text(error, Modifier.width(260.dp))
        playlists == null -> CircularProgressIndicator()
        else -> Column(Modifier.width(280.dp).heightIn(max = 320.dp).verticalScroll(rememberScrollState())) {
            playlists.forEach { playlist ->
                Row(
                    Modifier.fillMaxWidth().toggleable(playlist.contains, role = Role.Checkbox) { state.setInPlaylist(choice, playlist, it) }.padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(playlist.contains, null)
                    Text(playlist.title, Modifier.weight(1f).padding(horizontal = 14.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (playlist.isPrivate) Icon(Icons.Outlined.Lock, "Private", Modifier.size(20.dp))
                }
            }
        }
    }
    Spacer(Modifier.height(16.dp))
    NewPlaylistButton(state, choice.videoId)
}

/** Asks for a name and creates a playlist, with a video in it if there is one. */
@Composable
fun NewPlaylistButton(state: AppState, videoId: String?) {
    var open by remember { mutableStateOf(false) }
    PillButton("New playlist", { open = true }) { Icon(Icons.Default.Add, null) }
    if (!open) return
    if (!state.commentsReady) return Card("New playlist", { open = false }) {
        val website = state.websiteSignedIn != null
        Text(
            if (website) "Sign in on YouTube's own page to create playlists. You only do this once." else
                "Google lets apps create playlists only after a one-time setup, the same one as for writing comments. Saving to playlists you already have works without it.",
            Modifier.width(360.dp),
        )
        Row(Modifier.align(Alignment.End).padding(top = 12.dp)) {
            TextButton({
                open = false
                state.createPlaylistOnYouTube(videoId)
            }) { Text("Create on youtube.com") }
            TextButton({
                open = false
                state.saving = null
                state.openCommentSetup()
            }) { Text(if (website) "Sign in" else "Set up") }
        }
    }
    var title by remember { mutableStateOf("") }
    var private by remember { mutableStateOf(true) }
    DisposableEffect(Unit) { onDispose { state.typing = false } }
    Card("New playlist", { open = false }) {
        OutlinedTextField(title, { title = it.take(150) }, Modifier.width(320.dp).onFocusChanged { state.typing = it.isFocused }, label = { Text("Title") }, singleLine = true)
        Row(Modifier.padding(vertical = 12.dp).toggleable(private, role = Role.Switch) { private = it }, verticalAlignment = Alignment.CenterVertically) {
            Text(if (private) "Private: only you can see it" else "Public: anyone can see it", Modifier.width(260.dp))
            Switch(private, null)
        }
        Row(Modifier.align(Alignment.End)) {
            TextButton({ open = false }) { Text("Cancel") }
            TextButton({
                open = false
                state.createPlaylist(title, private, videoId)
            }, enabled = title.isNotBlank()) { Text("Create") }
        }
    }
}

@Composable
fun DeletePlaylistButton(playlist: PlaylistSummary, state: AppState) {
    var asking by remember { mutableStateOf(false) }
    PillButton("Delete playlist", { asking = true }, Color.Transparent) { Icon(Icons.Outlined.Delete, null) }
    if (asking) Card("Delete playlist", { asking = false }) {
        Text("“${playlist.title}” will be deleted from your YouTube account. This can't be undone.", Modifier.width(320.dp))
        Row(Modifier.align(Alignment.End).padding(top = 12.dp)) {
            TextButton({ asking = false }) { Text("Cancel") }
            TextButton({
                asking = false
                state.deletePlaylist(playlist)
            }) { Text("Delete") }
        }
    }
}

private val Shortcuts = listOf(
    "Play or pause" to "K or Space", "Back or forward 10 seconds" to "J / L", "Back or forward 5 seconds" to "← / →",
    "Louder or quieter" to "↑ / ↓", "Mute" to "M", "Full screen" to "F", "Theater mode" to "T", "Mini player" to "I",
    "Subtitles" to "C", "Next video" to "Shift + N", "Faster or slower" to "Shift + > / <", "Jump to 10% ... 90%" to "1 ... 9",
    "Next or previous Short" to "↓ / ↑", "Search" to "/", "Search in the video" to "Ctrl + F",
    "Repeat or save a part" to "R", "Start or end of the part" to "[ / ]", "Save a screenshot" to "S", "Go back" to "Esc", "This list" to "?",
)

@Composable
private fun ShortcutsDialog(onClose: () -> Unit) = Card("Keyboard shortcuts", onClose) {
    Column(Modifier.width(420.dp).verticalScroll(rememberScrollState())) {
        Shortcuts.forEach { (what, keys) ->
            Row(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                Text(what, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                Text(keys, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}
