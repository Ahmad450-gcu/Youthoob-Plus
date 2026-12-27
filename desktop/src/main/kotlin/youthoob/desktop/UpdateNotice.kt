package youthoob.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.SystemUpdateAlt
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import java.io.File
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import youthoob.shared.AppUpdates

/** Says that there is a new version, and gets it. [scope] outlives the pages, so that the download goes on. */
@Composable
fun UpdateNotice(updates: AppUpdates, scope: CoroutineScope, onInstall: (File) -> Unit) {
    val release = updates.found ?: return
    if (updates.hidden) return
    val progress = updates.progress
    val ready = updates.ready
    val links = LocalUriHandler.current
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp).background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(12.dp))
            .heightIn(min = 56.dp).padding(start = 20.dp, end = 8.dp),
        Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.SystemUpdateAlt, null)
        Text(
            when {
                ready != null -> "Youthoob+ ${release.version} is ready. The app closes, updates, and opens again."
                progress != null -> "Downloading Youthoob+ ${release.version}: ${(progress * 100).roundToInt()}%"
                else -> updates.message ?: "Youthoob+ ${release.version} is available. You have ${updates.version}."
            },
            Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium,
        )
        when {
            ready != null -> Button({ onInstall(ready) }) { Text("Update now") }
            progress != null -> LinearProgressIndicator({ progress }, Modifier.width(200.dp).padding(end = 12.dp), drawStopIndicator = {})
            else -> {
                TextButton({ links.openUri(AppUpdates.PAGE) }) { Text("What's new") }
                Button({ scope.launch { updates.download() } }) { Text("Download (${release.size / 1_000_000} MB)") }
            }
        }
        if (progress == null) IconButton({ updates.hidden = true }) { Icon(Icons.Default.Close, "Later") }
    }
}

/** The version, and a button to look for a new one, for the settings. */
@Composable
fun VersionRow(updates: AppUpdates) {
    val scope = rememberCoroutineScope()
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Text(updates.message ?: updates.found?.let { "Youthoob+ ${it.version} is available." } ?: "Youthoob+ ${updates.version ?: "(development version)"}", Modifier.weight(1f))
        if (updates.version != null) TextButton({ scope.launch { updates.check(byUser = true) } }, enabled = !updates.checking) { Text(if (updates.checking) "Looking…" else "Check for updates") }
    }
}

/**
 * Installs [installer] once this app has closed, and opens the new version. The commands are in a file, because a program that is
 * still running cannot be replaced. It names no folders itself, so that any user name works.
 */
fun startInstaller(installer: File) {
    val commands = File(installer.parentFile, "update.cmd")
    commands.writeText(updateCommands(installer.name, ProcessHandle.current().pid()))
    ProcessBuilder("cmd.exe", "/d", "/c", ".\\" + commands.name).directory(installer.parentFile)
        .redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start()
}

internal fun updateCommands(installer: String, process: Long) = """
    @echo off
    for /l %%i in (1,1,30) do (
      tasklist /fi "PID eq $process" /nh | find " $process " >nul || goto closed
      ping -n 2 127.0.0.1 >nul
    )
    :closed
    "%~dp0$installer" /passive /norestart
    if exist "%LOCALAPPDATA%\Youthoob\Youthoob.exe" start "" "%LOCALAPPDATA%\Youthoob\Youthoob.exe"
""".trimIndent().trim().replace("\n", "\r\n") + "\r\n"
