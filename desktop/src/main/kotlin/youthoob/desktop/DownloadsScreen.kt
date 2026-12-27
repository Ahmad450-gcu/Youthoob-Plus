package youthoob.desktop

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
import androidx.compose.material3.DropdownMenu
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
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = 24.dp, top = 16.dp, end = 24.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Downloads", Modifier.weight(1f), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            OutlinedButton({ openFolder(downloads.folder) }) { Text("Open folder") }
        }
        if (downloads.items.isEmpty()) return Centered { Text("Videos you download appear here and play without internet.") }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(18.dp)) {
            items(downloads.items, key = { it.video.id }) { DownloadRow(it, state) }
        }
    }
}

@Composable
private fun DownloadRow(item: Download, state: AppState) {
    var deleting by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).widthIn(max = 900.dp)) {
            VideoRow(item.video, state, 200.dp)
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
            item.done -> IconButton({ deleting = true }) { Icon(Icons.Outlined.Delete, "Delete") }
            else -> {
                if (error != null) TextButton({ state.downloads.retry(item) }) { Text("Try again") }
                IconButton({ state.downloads.remove(item) }) { Icon(Icons.Outlined.Close, "Cancel the download") }
            }
        }
    }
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
