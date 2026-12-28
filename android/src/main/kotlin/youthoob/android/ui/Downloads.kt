package youthoob.android.ui

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material.icons.automirrored.outlined.PlaylistAdd
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import youthoob.shared.DownloadPlaylist
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import youthoob.android.AppState
import youthoob.core.VideoSummary
import youthoob.core.formatSize
import youthoob.shared.Download

/** What to save of a video, or what can be done with the saved one. */
@Composable
fun DownloadSheet(video: VideoSummary, state: AppState) = Sheet({ state.choosingDownload = null }) {
    val saved = state.downloads.of(video.id)
    if (saved != null && saved.error == null) {
        Text(if (saved.done) "Saved on this phone" else "Downloading: ${(saved.progress * 100).toInt()}%", Modifier.padding(16.dp), style = MaterialTheme.typography.headlineSmall)
        SheetRow(Icons.Outlined.Delete, if (saved.done) "Delete download" else "Cancel download") {
            state.choosingDownload = null
            state.downloads.remove(saved)
        }
    } else {
        Text("Download", Modifier.padding(16.dp), style = MaterialTheme.typography.headlineSmall)
        for (quality in state.downloadQualities(video)) SheetRow(Icons.Outlined.Download, "Video, ${quality}p") { state.download(video, quality) }
        SheetRow(Icons.Outlined.Headphones, "Sound only") { state.download(video, 0) }
    }
}

@Composable
fun DownloadsScreen(state: AppState) = Column(Modifier.fillMaxSize()) {
    val downloads = state.downloads
    var chosen by remember { mutableStateOf<DownloadPlaylist?>(null) }
    val playlist = chosen?.takeIf { it in downloads.playlists }
    val shown = if (playlist == null) downloads.items.toList() else downloads.videosOf(playlist)
    var creating by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    BackBar("Downloads", state) { if (playlist != null) IconButton({ editing = true }) { Icon(Icons.Default.MoreVert, "Playlist options") } }
    if (downloads.items.isNotEmpty() || downloads.playlists.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp), Arrangement.spacedBy(8.dp)) {
        Chip("All", playlist == null) { chosen = null }
        for (list in downloads.playlists) Chip(list.name, list === playlist) { chosen = list }
        Chip("+ New playlist", false) { creating = true }
    }
    if (playlist != null && shown.isNotEmpty()) Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), Arrangement.spacedBy(8.dp)) {
        Button({ state.playDownloads(shown, shown.first()) }, Modifier.weight(1f)) { Text("Play all") }
        FilledTonalButton({ shown.shuffled().let { state.playDownloads(it, it.first()) } }, Modifier.weight(1f)) { Text("Shuffle") }
    }
    if (shown.isEmpty()) Message(if (playlist == null) "Videos that you download appear here, and play without internet." else "This playlist is empty. Choose All, and then ⋮ next to a video.")
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = roomBelow())) { items(shown, key = { it.video.id }) { DownloadRow(it, shown, playlist, state) } }

    if (creating) NameDialog("New playlist", "", "Create", { creating = false }) { chosen = downloads.createPlaylist(it) }
    var renaming by remember { mutableStateOf(false) }
    if (playlist != null && renaming) NameDialog("Rename playlist", playlist.name, "Rename", { renaming = false }) { downloads.rename(playlist, it) }
    if (playlist != null && editing) Sheet({ editing = false }) {
        SheetRow(Icons.Outlined.Edit, "Rename") {
            editing = false
            renaming = true
        }
        SheetRow(Icons.Outlined.Delete, "Delete playlist (the videos stay)") {
            editing = false
            downloads.delete(playlist)
        }
    }
}

@Composable
private fun NameDialog(title: String, before: String, action: String, onClose: () -> Unit, onName: (String) -> Unit) {
    var name by remember { mutableStateOf(before) }
    AlertDialog(
        onClose,
        confirmButton = {
            TextButton({
                onClose()
                onName(name)
            }, enabled = name.isNotBlank()) { Text(action) }
        },
        dismissButton = { TextButton(onClose) { Text("Cancel") } },
        title = { Text(title) },
        text = { OutlinedTextField(name, { name = it.take(100) }, label = { Text("Name") }, singleLine = true) },
    )
}

@Composable
private fun DownloadRow(item: Download, shown: List<Download>, playlist: DownloadPlaylist?, state: AppState) {
    val downloads = state.downloads
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val size = remember(item, item.done) { if (item.done) formatSize(item.file.length()) else "" }
    var menu by remember { mutableStateOf(false) }
    var asking by remember { mutableStateOf(false) }
    var choosing by remember { mutableStateOf(false) }
    var creating by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().clickable(enabled = item.done) { state.playDownloads(if (playlist == null) listOf(item) else shown, item) }.padding(start = 16.dp, top = 8.dp, bottom = 8.dp)) {
        Box(Modifier.width(160.dp)) { Thumbnail(item.video, Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))) }
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text(item.video.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(item.video.channel, color = muted, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val about = item.error ?: if (item.done) listOf(if (item.quality == 0) "Sound" else "${item.quality}p", size).joinToString(" • ") else "${(item.progress * 100).toInt()}%"
            Text(about, color = muted, style = MaterialTheme.typography.bodySmall)
            if (!item.done && item.error == null) LinearProgressIndicator({ item.progress }, Modifier.fillMaxWidth().padding(top = 6.dp))
        }
        if (item.error != null) IconButton({ state.download(item.video, item.quality) }) { Icon(Icons.Outlined.Refresh, "Try again", Modifier.size(22.dp)) }
        if (item.done) IconButton({ menu = true }) { Icon(Icons.Default.MoreVert, "More") }
        else IconButton({ downloads.remove(item) }) { Icon(Icons.Outlined.Delete, "Cancel", Modifier.size(22.dp)) }
    }
    if (menu) Sheet({ menu = false }) {
        @Composable
        fun entry(icon: ImageVector, text: String, action: () -> Unit) = SheetRow(icon, text) {
            menu = false
            action()
        }
        entry(Icons.AutoMirrored.Outlined.PlaylistAdd, "Add to playlist") { if (downloads.playlists.isEmpty()) creating = true else choosing = true }
        if (playlist != null) {
            if (item !== shown.first()) entry(Icons.Outlined.KeyboardArrowUp, "Move up") { downloads.move(playlist, item.video.id, later = false) }
            if (item !== shown.last()) entry(Icons.Outlined.KeyboardArrowDown, "Move down") { downloads.move(playlist, item.video.id, later = true) }
            entry(Icons.Outlined.Close, "Remove from this playlist") { downloads.setInPlaylist(playlist, item.video.id, false) }
        }
        entry(Icons.Outlined.Delete, "Delete download") { asking = true }
    }
    if (choosing) Sheet({ choosing = false }) {
        Text("Add to playlist", Modifier.padding(16.dp), style = MaterialTheme.typography.headlineSmall)
        for (list in downloads.playlists) {
            val contains = item.video.id in list
            Row(Modifier.fillMaxWidth().toggleable(contains, role = Role.Checkbox) { downloads.setInPlaylist(list, item.video.id, it) }.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Checkbox(contains, null)
                Text(list.name, Modifier.padding(start = 16.dp), style = MaterialTheme.typography.bodyLarge)
            }
        }
        SheetRow(Icons.Default.Add, "New playlist") {
            choosing = false
            creating = true
        }
    }
    if (creating) NameDialog("New playlist", "", "Create", { creating = false }) { downloads.createPlaylist(it, item.video.id) }
    if (asking) Sheet({ asking = false }) {
        Text("Delete this download?", Modifier.padding(16.dp), style = MaterialTheme.typography.headlineSmall)
        SheetRow(Icons.Outlined.Delete, "Delete") {
            asking = false
            downloads.remove(item)
        }
    }
}
