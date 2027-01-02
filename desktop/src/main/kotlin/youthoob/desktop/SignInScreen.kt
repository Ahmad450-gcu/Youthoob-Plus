package youthoob.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.awt.Desktop
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection
import java.net.URI

@Composable
fun SignInScreen(state: AppState) {
    var attempt by remember { mutableIntStateOf(0) }
    var byCode by remember { mutableStateOf(false) }
    // Stops asking Google as soon as the user leaves this screen.
    LaunchedEffect(attempt) { state.signIn() }

    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Centered {
        Text("Sign in with Google", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(20.dp))
        val code = state.signInCode
        val error = state.signInError
        when {
            error != null -> ErrorMessage(error) { attempt++ }
            code == null -> CircularProgressIndicator()
            state.websiteSignedIn != null && !byCode -> {
                Text("Sign in on Google's page, then press Allow there. This is all you ever need.")
                Spacer(Modifier.height(16.dp))
                Button(state::signInInside) { Text("Sign in") }
                Spacer(Modifier.height(14.dp))
                Text("If Google asks for a code, it is ${code.userCode}", color = muted)
                Spacer(Modifier.height(6.dp))
                TextButton({ byCode = true }) { Text("Sign in on another device instead") }
            }
            else -> {
                Text("Open Google's page and enter this code:")
                SelectionContainer {
                    Text(
                        code.userCode,
                        Modifier.padding(vertical = 16.dp).clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant).padding(horizontal = 28.dp, vertical = 14.dp),
                        fontSize = 34.sp, fontWeight = FontWeight.Bold, letterSpacing = 3.sp,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button({
                        copy(code.userCode)
                        runCatching { Desktop.getDesktop().browse(URI(code.pageUrl)) }
                    }) { Text("Copy code and open Google") }
                    OutlinedButton({ copy(code.userCode) }) { Text("Copy code") }
                }
                Spacer(Modifier.height(14.dp))
                Text(code.pageUrl, color = muted)
                Spacer(Modifier.height(20.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(10.dp))
                    Text("Waiting for you to approve it", color = muted)
                }
            }
        }
        Spacer(Modifier.height(28.dp))
        Column(Modifier.widthIn(max = 560.dp), Arrangement.spacedBy(6.dp)) {
            for (note in listOf(
                "Your password stays on Google's page. This app never sees it.",
                "Google does not approve of other apps signing in this way and could restrict the account, so use a spare one.",
                "While you are signed in, YouTube is told what you watch here. You can switch that off in Settings.",
                "Google's page will say you are signing in to YouTube on a TV.",
            )) Text(note, color = muted, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Start)
        }
    }
}

/** Shown in place of a list that only exists for a signed-in user. */
@Composable
fun SignInPrompt(title: String, state: AppState) {
    Centered {
        Icon(Icons.Outlined.AccountCircle, null, Modifier.size(72.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(12.dp))
        Text(title, style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(6.dp))
        Text("Sign in with Google to see this.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(16.dp))
        Button(state::openSignIn) { Text("Sign in") }
    }
}

private fun copy(text: String) {
    runCatching { Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(text), null) }
}
