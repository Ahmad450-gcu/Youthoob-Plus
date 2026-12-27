package youthoob.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp
import java.awt.Desktop
import java.awt.FileDialog
import java.awt.Frame
import java.io.File

private class Step(val title: String, val text: String, val button: String? = null, val page: String? = null)

private val Steps = listOf(
    Step("Create a project", "Sign in with the account you want to comment with. Give the project any name.", "Open Google Cloud", "https://console.cloud.google.com/projectcreate"),
    Step("Turn on the YouTube service", "Make sure your new project is selected at the top, then click Enable.", "Open YouTube Data API", "https://console.cloud.google.com/apis/library/youtube.googleapis.com"),
    Step(
        "Fill in the sign-in page", "Click Get started. Enter any app name and your email, and choose External. Then open Audience and click Publish app. " +
            "If you skip that last click, Google signs you out every 7 days.", "Open sign-in page", "https://console.cloud.google.com/auth/overview",
    ),
    Step("Create the key", "Click Create client, choose Desktop app, and create it. Then click Download JSON.", "Open clients", "https://console.cloud.google.com/auth/clients"),
)

/** Walks the user through getting their own key for Google's comment service. */
@Composable
fun CommentSetupScreen(state: AppState) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    var attempt by remember { mutableIntStateOf(0) }
    // Stops waiting for Google as soon as the user leaves this screen.
    LaunchedEffect(attempt) { if (attempt > 0) state.connectComments() }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(32.dp).widthIn(max = 720.dp), Arrangement.spacedBy(18.dp),
    ) {
        Text("Set up commenting", style = MaterialTheme.typography.headlineMedium)
        if (state.commentsReady) {
            Text("Ready. You comment as ${state.commentName ?: "your YouTube channel"}.")
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button({ state.back() }) { Text("Done") }
                OutlinedButton(state::disconnectComments) { Text("Disconnect") }
            }
            return@Column
        }
        Text("YouTube does not let the TV sign-in write comments. Google's official service does, with a free key of your own. You only do this once.", color = muted)
        Steps.forEachIndexed { index, step ->
            NumberedStep(index + 1, step.title, step.text) {
                step.page?.let { page -> OutlinedButton({ state.openInBrowser(page) }) { Text(step.button.orEmpty()) } }
            }
        }
        NumberedStep(5, "Choose the key file", if (state.hasCommentKey) "The key is saved, encrypted, on this computer." else "It is in your Downloads folder, and its name starts with \"client_secret\".") {
            val choose = { chooseFile()?.let { state.useCommentKey(it) }; Unit }
            if (state.hasCommentKey) TextButton(choose) { Text("Choose another file") } else Button(choose) { Text("Choose the file") }
        }
        NumberedStep(6, "Connect", "Pick the account you want to comment with. Google will say it has not verified this app, because it is your own. Click Advanced, then continue.") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Button({ attempt++ }, enabled = state.hasCommentKey && !state.connectingComments) { Text("Connect with Google") }
                if (state.connectingComments) {
                    CircularProgressIndicator(Modifier.padding(horizontal = 12.dp).size(18.dp), strokeWidth = 2.dp)
                    Text("Waiting for Google's page", color = muted)
                }
            }
        }
        state.commentSetupError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    }
}

@Composable
private fun NumberedStep(number: Int, title: String, text: String, action: @Composable () -> Unit) {
    Row {
        Text(
            "$number", Modifier.background(MaterialTheme.colorScheme.surfaceVariant, CircleShape).padding(horizontal = 11.dp, vertical = 5.dp),
            style = MaterialTheme.typography.titleSmall,
        )
        Column(Modifier.padding(start = 14.dp), Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant)
            action()
        }
    }
}

private fun chooseFile(): File? {
    val dialog = FileDialog(null as Frame?, "Choose the key file", FileDialog.LOAD)
    dialog.directory = File(System.getProperty("user.home"), "Downloads").path
    dialog.file = "*.json"
    dialog.isVisible = true
    return dialog.files.firstOrNull()
}
