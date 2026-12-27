package youthoob.desktop

import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** The bell in the top bar, with the latest videos from followed channels. */
@Composable
fun NotificationBell(state: AppState) {
    val uploads = state.uploads
    // Opening a video also closes the list.
    var open by remember(state.screen) { mutableStateOf(false) }
    Box {
        IconButton({
            open = true
            uploads.markRead()
        }) {
            BadgedBox({ if (uploads.unread > 0) Badge(containerColor = Color(0xFFFF0033), contentColor = Color.White) { Text(if (uploads.unread > 9) "9+" else "${uploads.unread}") } }) {
                Icon(Icons.Outlined.Notifications, "Notifications")
            }
        }
        DropdownMenu(open, { open = false }) {
            Column(Modifier.width(460.dp).padding(horizontal = 8.dp)) {
                Text("Notifications", Modifier.padding(8.dp), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                if (uploads.items.isEmpty()) {
                    Text("New videos from the channels you subscribe to appear here.", Modifier.padding(8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                uploads.items.take(20).forEach { key(it.id) { VideoRow(it, state, 130.dp) } }
            }
        }
    }
}
