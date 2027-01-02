package youthoob.desktop

import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import youthoob.shared.DownloadPlaylist
import youthoob.shared.Download
import java.awt.datatransfer.Transferable
import java.awt.datatransfer.DataFlavor
import java.awt.Toolkit
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.DownloadDone
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.awt.Desktop
import java.io.File
import youthoob.core.VideoDownloader
import youthoob.core.formatSize

@Composable
fun DownloadsScreen(state: AppState) {
    val downloads = state.downloads
    val playlist = state.downloadPlaylist?.takeIf { it in downloads.playlists }
    val shown = if (playlist == null) downloads.items.toList() else downloads.videosOf(playlist)
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = 24.dp, top = 16.dp, end = 24.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Downloads", Modifier.weight(1f), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            OutlinedButton({ openFolder(downloads.folder) }) { Text("Open folder") }
        }
        if (downloads.items.isEmpty() && downloads.playlists.isEmpty()) return Centered { Text("Videos you download appear here and play without internet.") }
        PlaylistChoice(playlist, state)
        if (playlist != null) PlaylistActions(playlist, shown, state)
        if (shown.isEmpty()) return Centered { Text(if (playlist == null) "Videos you download appear here and play without internet." else "This playlist is empty. Choose All, and then the bookmark next to a video.") }
        val scroll = rememberLazyListState()
        Box(Modifier.fillMaxSize()) {
            LazyColumn(Modifier.fillMaxSize(), scroll, contentPadding = PaddingValues(18.dp)) {
                items(shown, key = { it.video.id }) { DownloadRow(it, state, playlist) }
            }
            EdgeScrollbar(scroll)
        }
    }
}

@Composable
private fun PlaylistChoice(chosen: DownloadPlaylist?, state: AppState) {
    var creating by remember { mutableStateOf(false) }
    FlowRow(Modifier.padding(start = 24.dp, top = 12.dp, end = 24.dp), Arrangement.spacedBy(8.dp)) {
        FilterChip(chosen == null, { state.downloadPlaylist = null }, { Text("All") })
        for (playlist in state.downloads.playlists) FilterChip(chosen === playlist, { state.downloadPlaylist = playlist }, { Text(playlist.name) })
        FilterChip(false, { creating = true }, { Text("New playlist") }, leadingIcon = { Icon(Icons.Default.Add, null, Modifier.size(18.dp)) })
    }
    if (creating) NameCard("New playlist", "", "Create", state, { creating = false }) { state.downloadPlaylist = state.downloads.createPlaylist(it) }
}

@Composable
private fun PlaylistActions(playlist: DownloadPlaylist, videos: List<Download>, state: AppState) {
    var renaming by remember(playlist) { mutableStateOf(false) }
    var deleting by remember(playlist) { mutableStateOf(false) }
    FlowRow(Modifier.padding(start = 24.dp, top = 4.dp, end = 24.dp), Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) {
        if (videos.isNotEmpty()) {
            PillButton("Play all", { state.playAll(videos.map { it.video }, playlist.name) }) { Icon(Icons.Default.PlayArrow, null) }
            PillButton("Shuffle", { state.playAll(videos.map { it.video }.shuffled(), playlist.name) }) { Icon(Icons.Default.Shuffle, null) }
        }
        TextButton({ renaming = true }) { Text("Rename") }
        TextButton({ deleting = true }) { Text("Delete playlist") }
    }
    if (renaming) NameCard("Rename playlist", playlist.name, "Rename", state, { renaming = false }) { state.downloads.rename(playlist, it) }
    if (deleting) Card("Delete playlist", { deleting = false }) {
        Text("“${playlist.name}” will be deleted. The downloaded videos stay.", Modifier.width(320.dp))
        Row(Modifier.align(Alignment.End).padding(top = 12.dp)) {
            TextButton({ deleting = false }) { Text("Cancel") }
            TextButton({
                deleting = false
                state.downloadPlaylist = null
                state.downloads.delete(playlist)
            }) { Text("Delete") }
        }
    }
}

@Composable
private fun NameCard(title: String, before: String, action: String, state: AppState, onClose: () -> Unit, onName: (String) -> Unit) {
    var name by remember { mutableStateOf(before) }
    DisposableEffect(Unit) { onDispose { state.typing = false } }
    Card(title, onClose) {
        OutlinedTextField(name, { name = it.take(100) }, Modifier.width(320.dp).onFocusChanged { state.typing = it.isFocused }, label = { Text("Name") }, singleLine = true)
        Row(Modifier.align(Alignment.End).padding(top = 12.dp)) {
            TextButton(onClose) { Text("Cancel") }
            TextButton({
                onClose()
                onName(name)
            }, enabled = name.isNotBlank()) { Text(action) }
        }
    }
}

/** Puts a saved video in playlists, or takes it out. */
@Composable
private fun ChoosePlaylists(item: Download, state: AppState, onClose: () -> Unit) {
    val downloads = state.downloads
    var creating by remember { mutableStateOf(downloads.playlists.isEmpty()) }
    if (creating) return NameCard("New playlist", "", "Create", state, { if (downloads.playlists.isEmpty()) onClose() else creating = false }) {
        downloads.createPlaylist(it, item.video.id)
        onClose()
    }
    Card("Add to playlist", onClose) {
        Column(Modifier.width(280.dp).heightIn(max = 320.dp).verticalScroll(rememberScrollState())) {
            for (playlist in downloads.playlists) {
                val contains = item.video.id in playlist
                Row(
                    Modifier.fillMaxWidth().toggleable(contains, role = Role.Checkbox) { downloads.setInPlaylist(playlist, item.video.id, it) }.padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(contains, null)
                    Text(playlist.name, Modifier.weight(1f).padding(horizontal = 14.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), Arrangement.SpaceBetween) {
            TextButton({ creating = true }) { Text("New playlist") }
            TextButton(onClose) { Text("Done") }
        }
    }
}

@Composable
private fun DownloadRow(item: Download, state: AppState, playlist: DownloadPlaylist?) {
    var deleting by remember { mutableStateOf(false) }
    var choosing by remember { mutableStateOf(false) }
    // In a playlist a Short plays like any other video, so that the next one follows.
    val video = if (playlist == null) item.video else item.video.copy(isShort = false)
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).widthIn(max = 900.dp)) {
            VideoRow(video, state, 200.dp)
            if (!item.done && item.error == null) LinearProgressIndicator({ item.progress }, Modifier.fillMaxWidth().padding(horizontal = 6.dp))
        }
        val error = item.error
        Text(
            when {
                error != null -> error
                !item.done -> "${(item.progress * 100).toInt()}%"
                else -> "${downloadLabel(item.quality)} • ${formatSize(item.file.length())}"
            },
            Modifier.padding(horizontal = 16.dp).widthIn(max = 220.dp),
            color = if (error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        when {
            deleting -> {
                TextButton({ state.downloads.remove(item) }) { Text("Delete file", color = MaterialTheme.colorScheme.error) }
                TextButton({ deleting = false }) { Text("Keep") }
            }
            playlist != null -> {
                IconButton({ state.downloads.move(playlist, item.video.id, later = false) }) { Icon(Icons.Default.KeyboardArrowUp, "Move up") }
                IconButton({ state.downloads.move(playlist, item.video.id, later = true) }) { Icon(Icons.Default.KeyboardArrowDown, "Move down") }
                IconButton({ state.downloads.setInPlaylist(playlist, item.video.id, false) }) { Icon(Icons.Outlined.Close, "Remove from this playlist") }
            }
            item.done -> {
                IconButton({ choosing = true }) { Icon(Icons.Outlined.BookmarkBorder, "Add to playlist") }
                IconButton({ deleting = true }) { Icon(Icons.Outlined.Delete, "Delete") }
            }
            else -> {
                if (error != null) TextButton({ state.downloads.retry(item) }) { Text("Try again") }
                IconButton({ state.downloads.remove(item) }) { Icon(Icons.Outlined.Close, "Cancel the download") }
            }
        }
    }
    if (choosing) ChoosePlaylists(item, state) { choosing = false }
}

/** Offers the qualities under a video, and then shows how far the download is. */
@Composable
fun DownloadButton(watch: Screen.Watch, state: AppState, player: PlayerController, compact: Boolean = false) {
    val details = watch.stream?.details
    val item = state.downloads.of(watch.videoId)
    if (item == null && (details == null || details.isLive)) return
    var open by remember { mutableStateOf(false) }
    DisposableEffect(open) {
        player.menuOpen = open
        onDispose { player.menuOpen = false }
    }
    @Composable
    fun option(text: String, action: () -> Unit) = DropdownMenuItem({ Text(text) }, {
        open = false
        action()
    })
    Box {
        PillButton(
            when {
                item == null -> if (compact) "" else "Download"
                item.error != null -> "Download failed"
                item.done -> "Downloaded"
                else -> "${(item.progress * 100).toInt()}%"
            }, { open = true },
        ) { Icon(if (item?.done == true) Icons.Outlined.DownloadDone else Icons.Outlined.Download, if (compact) "Download" else null, Modifier.size(20.dp)) }
        DropdownMenu(open, { open = false }) {
            when {
                item == null -> (VideoDownloader.qualities(details!!) + 0).forEach { quality ->
                    option(downloadLabel(quality)) { state.download(watch, quality) }
                }
                item.done -> {
                    option("Show in folder") { openFolder(item.file.parentFile) }
                    option("See all downloads") { state.openDownloads() }
                }
                else -> {
                    if (item.error != null) option("Try again") { state.downloads.retry(item) }
                    option("Cancel") { state.downloads.remove(item) }
                    option("See all downloads") { state.openDownloads() }
                }
            }
        }
    }
}

private fun downloadLabel(quality: Int) = if (quality == 0) "Audio only" else qualityLabel(quality)

/** Opens the folder with [file] selected. */
fun showInFolder(file: File) {
    runCatching { ProcessBuilder("explorer.exe", "/select,", file.absolutePath).start() }.onFailure { openFolder(file.parentFile) }
}

/** Puts the file itself on the clipboard, as copying it in Explorer does. */
fun copyFile(file: File): Boolean = runCatching {
    val content = object : Transferable {
        override fun getTransferDataFlavors() = arrayOf(DataFlavor.javaFileListFlavor)
        override fun isDataFlavorSupported(flavor: DataFlavor) = flavor == DataFlavor.javaFileListFlavor
        override fun getTransferData(flavor: DataFlavor): Any = listOf(file)
    }
    Toolkit.getDefaultToolkit().systemClipboard.setContents(content, null)
}.isSuccess

private fun openFolder(folder: File) {
    runCatching {
        folder.mkdirs()
        Desktop.getDesktop().open(folder)
    }
}
