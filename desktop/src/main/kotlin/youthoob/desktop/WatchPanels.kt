package youthoob.desktop

import youthoob.shared.glassPanel
import youthoob.shared.LocalGlass
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Comment
import androidx.compose.material.icons.automirrored.outlined.ManageSearch
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import youthoob.core.formatCount
import youthoob.core.shortAge
import youthoob.shared.VideosIcon

/** What can be open beside a video in place of the suggestions, which then move below it. */
enum class SidePanel { DESCRIPTION, COMMENTS }

private val PanelShape = RoundedCornerShape(12.dp)

@Composable
private fun panelColor() = lerp(MaterialTheme.colorScheme.background, MaterialTheme.colorScheme.onBackground, 0.08f)

/** The strip at the right edge that opens the panels. */
@Composable
internal fun PanelButtons(watch: Screen.Watch, state: AppState, modifier: Modifier) =
    Column(modifier.width(56.dp), Arrangement.spacedBy(16.dp), Alignment.CenterHorizontally) {
        PanelButton(VideosIcon, "More videos", false) { state.showPanel(watch, null) }
        PanelButton(Icons.Outlined.Info, "Description", watch.panel == SidePanel.DESCRIPTION) { state.showPanel(watch, SidePanel.DESCRIPTION) }
        PanelButton(Icons.AutoMirrored.Outlined.Comment, "Comments", watch.panel == SidePanel.COMMENTS) { state.showPanel(watch, SidePanel.COMMENTS) }
        if (watch.canSearchInside) PanelButton(Icons.AutoMirrored.Outlined.ManageSearch, "Transcript", watch.transcript != null) { state.toggleTranscript(watch) }
    }

@Composable
private fun PanelButton(icon: ImageVector, name: String, on: Boolean, onClick: () -> Unit) {
    val pointer = remember { MutableInteractionSource() }
    val hovered by pointer.collectIsHoveredAsState()
    Column(Modifier.hoverable(pointer).clickableRow(role = Role.Button, onClick = onClick), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(48.dp).clip(RoundedCornerShape(8.dp)).background(if (on || hovered) MaterialTheme.colorScheme.onBackground.copy(alpha = 0.1f) else Color.Transparent), Alignment.Center,
        ) { Icon(icon, null) }
        Text(name, Modifier.height(16.dp), style = MaterialTheme.typography.labelSmall, lineHeight = 16.sp, maxLines = 1, softWrap = false)
    }
}

/** The panel that is open beside [watch]. */
@Composable
internal fun OpenPanel(watch: Screen.Watch, state: AppState, player: PlayerController, modifier: Modifier) {
    val seek = { time: Long -> player.seekTo(time.toDouble()) }
    val frame = if (LocalGlass.current != null) modifier.glassPanel(12.dp).clip(PanelShape) else modifier.clip(PanelShape).background(panelColor())
    val transcript = watch.transcript
    when {
        transcript != null -> key(transcript) { TranscriptPanel(transcript, watch, state, player, frame) }
        watch.panel == SidePanel.DESCRIPTION -> DescriptionPanel(watch, state, frame.border(1.dp, MaterialTheme.colorScheme.outlineVariant, PanelShape), seek)
        watch.panel == SidePanel.COMMENTS -> CommentsPanel(watch, state, frame.border(1.dp, MaterialTheme.colorScheme.outlineVariant, PanelShape), seek)
    }
}

@Composable
private fun CloseButton(watch: Screen.Watch, state: AppState, modifier: Modifier = Modifier) =
    IconButton({ state.showPanel(watch, null) }, modifier.size(40.dp)) { Icon(Icons.Default.Close, "Close") }

@Composable
internal fun DescriptionPanel(watch: Screen.Watch, state: AppState, modifier: Modifier, onTime: (Long) -> Unit) {
    val page = watch.page
    val details = watch.stream?.details
    val channel = details?.channel ?: watch.summary?.channel.orEmpty()
    val scroll = rememberScrollState()
    Box(modifier) {
        Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(start = 16.dp, end = 32.dp, bottom = 24.dp)) {
            Row(Modifier.padding(top = 16.dp)) {
                Text(
                    details?.title ?: watch.summary?.title.orEmpty(), Modifier.weight(1f).padding(start = 4.dp, end = 8.dp),
                    style = MaterialTheme.typography.titleLarge, fontSize = 24.sp, lineHeight = 34.sp,
                )
                CloseButton(watch, state)
            }
            Row(Modifier.padding(top = 4.dp).channelLink(details?.channelId ?: watch.summary?.channelId, state), verticalAlignment = Alignment.CenterVertically) {
                ChannelPicture(page.channelAvatarUrl ?: watch.summary?.channelAvatarUrl, channel, 36.dp)
                Text(channel, Modifier.padding(start = 8.dp), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Row(Modifier.fillMaxWidth().padding(top = 22.dp, bottom = 16.dp)) {
                val time = page.published?.let { runCatching { OffsetDateTime.parse(it) }.getOrNull() }
                val facts = listOfNotNull(
                    page.likes?.let { formatCount(it) to "Likes" },
                    page.viewCount?.let { formatCount(it) to "Views" },
                    time?.let { "${it.year}" to it.format(DateTimeFormatter.ofPattern("MMM d", Locale.US)) } ?: page.published?.let { shortAge(it).removeSuffix(" ago") to "Ago" },
                )
                for ((value, name) in facts) Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(value, style = MaterialTheme.typography.titleLarge, maxLines = 1)
                    Text(name, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium, maxLines = 1)
                }
            }
            if (page.description.isNotBlank()) {
                var open by remember(page) { mutableStateOf(false) }
                var isLong by remember(page) { mutableStateOf(false) }
                Column(Modifier.fillMaxWidth().clip(PanelShape).background(MaterialTheme.colorScheme.onBackground.copy(alpha = 0.1f)).padding(12.dp)) {
                    SelectionContainer {
                        Text(
                            linkedText(page.description, state::openLink, onTime), style = MaterialTheme.typography.bodyMedium,
                            maxLines = if (open) Int.MAX_VALUE else 16, overflow = TextOverflow.Ellipsis, onTextLayout = { if (it.hasVisualOverflow) isLong = true },
                        )
                    }
                    if (isLong) Text(if (open) "Show less" else "...more", Modifier.clickableRow { open = !open }, style = MaterialTheme.typography.titleSmall)
                }
            }
            if (page.chapters.isNotEmpty()) Chapters(page.chapters, onTime)
            if (watch.canSearchInside) {
                Text("Transcript", Modifier.padding(top = 20.dp, bottom = 12.dp), style = MaterialTheme.typography.titleLarge)
                PillButton("Show transcript", { state.openTranscript(watch) }, linkColor().copy(alpha = 0.15f), linkColor())
            }
        }
        VerticalScrollbar(rememberScrollbarAdapter(scroll), Modifier.align(Alignment.CenterEnd).fillMaxHeight(), style = scrollbarStyle())
    }
}

@Composable
internal fun CommentsPanel(watch: Screen.Watch, state: AppState, modifier: Modifier, onTime: (Long) -> Unit) {
    val scroll = rememberScrollState()
    val list = watch.comments
    Column(modifier) {
        Row(Modifier.height(56.dp).padding(start = 16.dp, end = 3.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Comments", style = MaterialTheme.typography.titleLarge)
            Text(list?.total?.let(::formatCount).orEmpty(), Modifier.weight(1f).padding(start = 8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge, maxLines = 1)
            if (list?.started == true && !list.disabled) SortMenu(watch, state, named = false)
            CloseButton(watch, state)
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(start = 16.dp, end = 24.dp, top = 16.dp), Arrangement.spacedBy(16.dp)) {
                if (list != null) CommentLines(list, state, 24.dp, onTime)
            }
            VerticalScrollbar(rememberScrollbarAdapter(scroll), Modifier.align(Alignment.CenterEnd).fillMaxHeight(), style = scrollbarStyle())
        }
        if (list?.started == true && !list.disabled) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(Modifier.padding(16.dp)) { OwnComment(list, state) }
        }
    }
    val nearEnd by remember { derivedStateOf { scroll.maxValue != Int.MAX_VALUE && scroll.value > scroll.maxValue - 900 } }
    LaunchedEffect(nearEnd, list?.loading, watch.stream != null) {
        if (watch.stream == null && !watch.official) return@LaunchedEffect
        if (list == null) state.loadComments(watch) else if (nearEnd && list.error == null) state.loadMore(list)
    }
}
