package youthoob.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import youthoob.core.ChatMessage
import youthoob.core.ChatRole

/** The chat beside a livestream. Reading works without an account. */
@Composable
fun LiveChatPanel(watch: Screen.Watch, state: AppState, modifier: Modifier) {
    LaunchedEffect(watch) { state.followChat(watch) }
    if (!watch.hasChat) return
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val scroll = rememberLazyListState()
    // Follows new messages until the user scrolls up to read.
    val atEnd by remember { derivedStateOf { !scroll.canScrollForward } }
    var follows by remember { mutableStateOf(true) }
    LaunchedEffect(scroll.isScrollInProgress) { if (!scroll.isScrollInProgress) follows = atEnd }
    LaunchedEffect(watch.chat.lastOrNull()?.id) { if (follows && watch.chat.isNotEmpty()) scroll.scrollToItem(watch.chat.lastIndex) }
    Column(modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp)).clip(RoundedCornerShape(12.dp))) {
        Text("Live chat", Modifier.padding(horizontal = 16.dp, vertical = 12.dp), style = MaterialTheme.typography.titleMedium)
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Box(Modifier.weight(1f).fillMaxWidth()) {
            LazyColumn(Modifier.fillMaxSize(), scroll, PaddingValues(vertical = 8.dp)) { items(watch.chat, key = { it.id }) { ChatLine(it) } }
            if (watch.chat.isEmpty()) CircularProgressIndicator(Modifier.align(Alignment.Center))
            if (!follows) {
                val scope = rememberCoroutineScope()
                IconButton({
                    follows = true
                    scope.launch { scroll.scrollToItem(watch.chat.lastIndex.coerceAtLeast(0)) }
                }, Modifier.align(Alignment.BottomCenter).padding(8.dp).background(MaterialTheme.colorScheme.surfaceVariant, CircleShape)) { Icon(Icons.Default.ArrowDownward, "Newest messages") }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Text(
            "Chat on youtube.com", Modifier.fillMaxWidth().clickable { state.openInBrowser("https://www.youtube.com/watch?v=${watch.videoId}") }.padding(14.dp),
            color = muted, style = MaterialTheme.typography.bodyMedium,
        )
    }
}

@Composable
private fun ChatLine(message: ChatMessage) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val paid = message.amount != null
    Row(
        Modifier.fillMaxWidth().then(if (paid) Modifier.padding(horizontal = 12.dp, vertical = 4.dp).background(Color(0xFF00695C), RoundedCornerShape(8.dp)) else Modifier)
            .padding(horizontal = if (paid) 12.dp else 24.dp, vertical = if (paid) 8.dp else 4.dp),
    ) {
        ChannelPicture(message.avatarUrl, message.author.removePrefix("@"), 24.dp)
        Spacer(Modifier.width(16.dp))
        val name = when {
            paid -> Color.White
            message.role == ChatRole.OWNER -> Color(0xFFFFD600)
            message.role == ChatRole.MODERATOR -> Color(0xFF5E84F1)
            message.role == ChatRole.MEMBER -> Color(0xFF2BA640)
            else -> muted
        }
        Text(
            buildAnnotatedString {
                withStyle(SpanStyle(name, fontWeight = FontWeight.Medium)) { append(message.author) }
                message.amount?.let { append("  $it") }
                append("  ${message.text}")
            },
            color = if (paid) Color.White else Color.Unspecified, style = MaterialTheme.typography.bodyMedium, fontSize = 13.sp,
        )
    }
}
