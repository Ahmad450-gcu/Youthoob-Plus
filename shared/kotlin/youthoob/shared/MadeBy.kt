package youthoob.shared

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

const val MADE_BY = "Developed by Muhammad Ahmad - GCU Student"
const val SUGGESTIONS = "ahmadmaqbool4500@gmail.com"

/** The small print at the end of a page. The address starts an email. */
@Composable
fun MadeBy(modifier: Modifier = Modifier, centered: Boolean = true) {
    val links = LocalUriHandler.current
    val style = MaterialTheme.typography.bodySmall
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    val align = if (centered) TextAlign.Center else TextAlign.Start
    Column(modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalAlignment = if (centered) Alignment.CenterHorizontally else Alignment.Start) {
        Text(MADE_BY, color = color, textAlign = align, style = style)
        // Not every device has a program for email.
        Text(
            "Any Suggestions? Email at: $SUGGESTIONS", Modifier.clickable { runCatching { links.openUri("mailto:$SUGGESTIONS") } }.padding(vertical = 4.dp),
            color = color, textAlign = align, style = style,
        )
    }
}
