package youthoob.android.ui

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import java.io.File
import youthoob.android.AppState

/** Says above the page that there is a new version, and gets it. */
@Composable
fun UpdateNotice(state: AppState) {
    val updates = state.updates
    val release = updates.found ?: return
    if (updates.hidden) return
    val progress = updates.progress
    val ready = updates.ready
    val context = LocalContext.current
    Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceVariant)) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, top = 6.dp, bottom = 6.dp, end = 4.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            Text(
                when {
                    ready != null -> "Youthoob+ ${release.version} is ready"
                    progress != null -> "Downloading Youthoob+ ${release.version}: ${(progress * 100).toInt()}%"
                    else -> updates.message ?: "Youthoob+ ${release.version} is available"
                },
                Modifier.weight(1f).padding(vertical = 10.dp), style = MaterialTheme.typography.bodyMedium,
            )
            if (ready != null) PillButton("Install", { install(context, ready) }, strong = true)
            else if (progress == null) PillButton("Download", state::downloadUpdate, strong = true)
            if (progress == null) IconButton({ updates.hidden = true }) { Icon(Icons.Default.Close, "Later") }
        }
        if (progress != null) LinearProgressIndicator({ progress }, Modifier.fillMaxWidth(), drawStopIndicator = {})
    }
}

/** The version in the settings. Looks for a new one when tapped. */
@Composable
fun VersionRow(state: AppState) {
    val updates = state.updates
    Column(Modifier.fillMaxWidth().clickable(enabled = !updates.checking) { state.checkForUpdate() }.padding(16.dp)) {
        Text(if (updates.checking) "Looking for a new version…" else "Check for updates", style = MaterialTheme.typography.bodyLarge)
        Text(
            updates.message ?: updates.found?.let { "Youthoob+ ${it.version} is available" } ?: "Youthoob+ ${updates.version}",
            color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall,
        )
    }
}

/** Android asks the user, and lets them allow it for this app the first time. It only accepts a file signed like this app. */
private fun install(context: Context, file: File) {
    val shared = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    context.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(shared, "application/vnd.android.package-archive").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
}
