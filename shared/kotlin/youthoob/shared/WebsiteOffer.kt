package youthoob.shared

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp

/** Above Home, for those who signed in before the app had YouTube's website. Shown until they answer it. */
@Composable
fun WebsiteOffer(onSignIn: () -> Unit, onLater: () -> Unit, modifier: Modifier = Modifier) = Row(
    modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant).padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
    Arrangement.spacedBy(4.dp), Alignment.CenterVertically,
) {
    Column(Modifier.weight(1f)) {
        Text("Sign in once more", color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleSmall)
        Text("For your real Home, comments and playlists", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
    }
    Button(onSignIn) { Text("Sign in") }
    IconButton(onLater) { Icon(Icons.Default.Close, "Not now", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
}
