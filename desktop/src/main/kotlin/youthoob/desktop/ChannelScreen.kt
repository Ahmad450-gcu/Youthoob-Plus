package youthoob.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import youthoob.core.Channel
import youthoob.core.ChannelTab
import youthoob.core.VideoOrder

@Composable
fun ChannelScreen(page: Screen.ChannelPage, state: AppState) {
    val channel = page.channel
    val error = page.error
    when {
        error != null -> Centered { ErrorMessage(error) { state.loadChannel(page) } }
        channel == null -> Centered { CircularProgressIndicator() }
        else -> {
            val list = page.lists[page.tab] ?: return Column(Modifier.padding(18.dp)) {
                ChannelHeader(page, channel, state)
                Text("This channel has no videos.", Modifier.padding(24.dp))
            }
            key(list) {
                LaunchedEffect(Unit) { if (list.isEmpty && list.error == null) state.loadMore(list) }
                VideoGrid(list, state, asRows = false, header = { ChannelHeader(page, channel, state) })
            }
        }
    }
}

@Composable
private fun ChannelHeader(page: Screen.ChannelPage, channel: Channel, state: AppState) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val info = channel.summary
    Column(Modifier.fillMaxWidth()) {
        if (channel.bannerUrl != null) {
            AsyncImage(
                channel.bannerUrl, null, Modifier.fillMaxWidth().aspectRatio(6.2f).clip(RoundedCornerShape(16.dp)),
                contentScale = ContentScale.Crop,
            )
        }
        Row(Modifier.padding(vertical = 18.dp), verticalAlignment = Alignment.CenterVertically) {
            ChannelPicture(info.avatarUrl, info.name, 160.dp)
            Spacer(Modifier.width(22.dp))
            Column(Modifier.weight(1f), Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(info.name, style = MaterialTheme.typography.headlineLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (channel.verified) {
                        Spacer(Modifier.width(8.dp))
                        Icon(Icons.Default.CheckCircle, "Verified", Modifier.size(18.dp), tint = muted)
                    }
                }
                info.subscribers?.let { Text("${formatCount(it)} subscribers", color = muted) }
                if (info.description.isNotBlank()) {
                    var open by remember { mutableStateOf(false) }
                    Text(
                        linkedText(info.description, state::openLink) {}, Modifier.clickable { open = !open }, color = muted,
                        style = MaterialTheme.typography.bodyMedium, maxLines = if (open) Int.MAX_VALUE else 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                SubscribeButton(info.id, state)
                state.actionError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(26.dp)) {
            channel.tabs.keys.forEach { tab ->
                val on = tab == page.tab
                Column(Modifier.width(IntrinsicSize.Max).clickableRow { page.tab = tab }) {
                    Text(
                        tab.title, Modifier.padding(vertical = 10.dp), color = if (on) MaterialTheme.colorScheme.onBackground else muted,
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Box(Modifier.fillMaxWidth().height(2.dp).background(if (on) MaterialTheme.colorScheme.onBackground else Color.Transparent))
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        if (page.tab == ChannelTab.VIDEOS) {
            Chips(VideoOrder.entries, page.order, { it.title }, Modifier) { state.changeOrder(page, it) }
        } else {
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
fun SubscribeButton(channelId: String, state: AppState) {
    val colors = MaterialTheme.colorScheme
    val subscribed = state.subscriptions[channelId] == true
    PillButton(
        if (subscribed) "Subscribed" else "Subscribe", { state.toggleSubscription(channelId) },
        background = if (subscribed) colors.surfaceVariant else colors.onBackground,
        content = if (subscribed) colors.onBackground else colors.background,
    )
}

@Composable
fun PillButton(
    text: String,
    onClick: () -> Unit,
    background: Color = MaterialTheme.colorScheme.surfaceVariant,
    content: Color = MaterialTheme.colorScheme.onBackground,
    height: Dp = 40.dp,
    icon: (@Composable () -> Unit)? = null,
) {
    Row(
        Modifier.height(height).clip(CircleShape).background(background).clickable(onClick = onClick).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (icon != null) CompositionLocalProvider(LocalContentColor provides content) { icon() }
        if (text.isNotEmpty()) Text(text, color = content, style = MaterialTheme.typography.labelLarge, maxLines = 1)
    }
}
