package youthoob.desktop

import youthoob.shared.glassCircle
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.filled.Close
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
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
        // The click that closes the list can reach the bell too, and must not open it again.
        var closedAt by remember { mutableStateOf(0L) }
        fun close() {
            open = false
            closedAt = System.nanoTime()
        }
        IconButton({
            if (open) close() else if (System.nanoTime() - closedAt > 300_000_000) {
                open = true
                uploads.markRead()
            }
        }) {
            BadgedBox({ if (uploads.unread > 0) Badge(containerColor = Color(0xFFFF0033), contentColor = Color.White) { Text(if (uploads.unread > 9) "9+" else "${uploads.unread}") } }) {
                Icon(Icons.Outlined.Notifications, "Notifications", Modifier.glassCircle())
            }
        }
        // Short enough to fit below the bell, which then stays in reach.
        val tallest = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() } - 100.dp
        DropdownMenu(open, ::close) {
            Row(Modifier.width(476.dp).padding(start = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Notifications", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                IconButton(::close) { Icon(Icons.Default.Close, "Close notifications") }
            }
            val scroll = rememberScrollState()
            Box(Modifier.width(476.dp).heightIn(max = (tallest - 64.dp).coerceIn(160.dp, 720.dp))) {
                Column(Modifier.verticalScroll(scroll).padding(start = 8.dp, end = 16.dp)) {
                    if (uploads.items.isEmpty()) {
                        Text("New videos from the channels you subscribe to appear here.", Modifier.padding(8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    uploads.items.take(20).forEach { key(it.id) { VideoRow(it, state, 130.dp) } }
                }
                if (scroll.maxValue in 1..<Int.MAX_VALUE) Box(Modifier.matchParentSize(), Alignment.CenterEnd) {
                    VerticalScrollbar(rememberScrollbarAdapter(scroll), Modifier.fillMaxHeight(), style = scrollbarStyle())
                }
            }
        }
    }
}
