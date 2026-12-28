package youthoob.desktop

import youthoob.shared.LocalSkin
import youthoob.shared.skinEdge
import youthoob.shared.coverBackground
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.material.icons.outlined.PersonRemove
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.TrendingUp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import youthoob.core.Channel
import youthoob.core.ChannelMark
import youthoob.core.FilterGroup
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.ui.text.font.FontWeight
import youthoob.core.ChannelTab
import youthoob.core.VideoOrder
import youthoob.core.formatSubscribers
import youthoob.shared.MarkIcon
import youthoob.shared.VideosIcon
import youthoob.shared.PeopleIcon
import youthoob.shared.SearchIcon

@Composable
fun ChannelScreen(page: Screen.ChannelPage, state: AppState) {
    val channel = page.channel
    val error = page.error
    when {
        error != null -> Centered { ErrorMessage(error) { state.loadChannel(page) } }
        channel == null -> Centered { CircularProgressIndicator() }
        else -> {
            val list = page.list ?: return Column(Modifier.padding(18.dp)) {
                ChannelHeader(page, channel, state)
                Text("This channel has no videos.", Modifier.padding(24.dp))
            }
            key(list) {
                LaunchedEffect(Unit) { if (list.isEmpty && list.error == null) state.loadMore(list) }
                VideoGrid(
                    list, state, asRows = false, sticky = { ChannelTabs(page, channel, state) },
                    above = if (page.found == null && (page.tab == ChannelTab.VIDEOS || page.tab == ChannelTab.SHORTS)) ({
                        Box(Modifier.padding(top = 4.dp, bottom = 12.dp)) { Chips(VideoOrder.entries, page.orders[page.tab] ?: VideoOrder.LATEST, { it.title }, start = 8.dp) { state.changeOrder(page, it) } }
                    }) else if (page.found == null && list.filters.isNotEmpty()) ({ SortBy(list.filters.first()) { state.sortTab(page, page.tab, it) } }) else null,
                    header = { ChannelHeader(page, channel, state) },
                )
            }
            if (page.showsAbout) AboutDialog(page, channel, state)
        }
    }
}

/** Keeps the heading and the tabs in line with the lists below them. */
@Composable
private fun Aligned(content: @Composable () -> Unit) = BoxWithConstraints(Modifier.fillMaxWidth()) {
    val place = channelPlace(maxWidth)
    Box(Modifier.padding(start = place.start + 10.dp).width(place.width - 20.dp)) { content() }
}

@Composable
private fun ChannelHeader(page: Screen.ChannelPage, channel: Channel, state: AppState) = Aligned {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val type = MaterialTheme.typography
    val info = channel.summary
    val mark = if (info.mark == ChannelMark.NONE && channel.verified) ChannelMark.VERIFIED else info.mark
    Column(Modifier.fillMaxWidth()) {
        if (channel.bannerUrl != null) {
            AsyncImage(channel.bannerUrl, null, Modifier.fillMaxWidth().aspectRatio(6.2f).clip(RoundedCornerShape(12.dp)), contentScale = ContentScale.Crop)
        }
        Row(Modifier.padding(top = 18.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            ChannelPicture(info.avatarUrl, info.name, 160.dp)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f), Arrangement.spacedBy(15.dp)) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(info.name, Modifier.weight(1f, fill = false), style = type.headlineLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        MarkIcon(mark, Modifier.padding(start = 8.dp), 24.dp, large = true, color = MaterialTheme.colorScheme.onBackground)
                    }
                    Row(Modifier.padding(top = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                        info.handle?.let { Text(it, Modifier.padding(end = 8.dp), style = type.titleSmall) }
                        info.subscribers?.let { Fact(PeopleIcon, "subscribers", formatSubscribers(it)) }
                        channel.videoCount?.let { Fact(VideosIcon, "videos", formatSubscribers(it)) }
                    }
                }
                if (info.description.isNotBlank()) Row(Modifier.widthIn(max = 640.dp).clickableRow("More about this channel") { state.showAbout(page) }) {
                    Text(info.description.trim().replace('\n', ' '), Modifier.weight(1f, fill = false), muted, style = type.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(" ...more", style = type.titleSmall, maxLines = 1)
                }
                channel.link?.let { link ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Link, null, Modifier.padding(end = 4.dp).size(14.dp), linkColor())
                        Text(link.address, Modifier.pointerHoverIcon(PointerIcon.Hand).clickableRow { state.openLink(link.url) }, linkColor(), style = type.bodyMedium, maxLines = 1)
                        channel.moreLinks?.let { more -> Text(" $more", Modifier.clickableRow { state.showAbout(page) }, style = type.titleSmall, maxLines = 1) }
                    }
                }
                SubscribeButton(info.id, state)
                state.actionError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        }
    }
}

/** The orders that YouTube offers for the playlists of a channel. */
@Composable
private fun SortBy(orders: FilterGroup, onPick: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box(Modifier.padding(start = 10.dp, top = 12.dp, bottom = 12.dp)) {
        Row(Modifier.clickableRow { open = true }.padding(vertical = 6.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            Icon(Icons.AutoMirrored.Filled.Sort, null)
            Text(orders.title, style = MaterialTheme.typography.titleSmall)
        }
        DropdownMenu(open, { open = false }) {
            orders.filters.forEach { order ->
                DropdownMenuItem({ Text(order.title, fontWeight = if (order.chosen) FontWeight.Bold else null) }, {
                    open = false
                    order.code?.let(onPick)
                })
            }
        }
    }
}

/** A number behind a small picture of what it counts. */
@Composable
private fun Fact(icon: ImageVector, what: String, number: String) {
    Icon(icon, what, Modifier.size(14.dp))
    Text(number, Modifier.padding(start = 4.dp, end = 10.dp), style = MaterialTheme.typography.bodyMedium)
}

/** The tabs, which stay at the top while the page moves under them. */
@Composable
private fun ChannelTabs(page: Screen.ChannelPage, channel: Channel, state: AppState) {
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    // The page moves under it.
    Column(Modifier.fillMaxWidth().coverBackground(colors.background)) {
        Aligned {
            Row(Modifier.height(47.dp).horizontalScroll(rememberScrollState()), Arrangement.spacedBy(24.dp), Alignment.CenterVertically) {
                channel.tabs.keys.forEach { tab ->
                    val on = page.found == null && tab == page.tab
                    val pointer = remember { MutableInteractionSource() }
                    val hovered by pointer.collectIsHoveredAsState()
                    Box(Modifier.fillMaxHeight().width(IntrinsicSize.Max).widthIn(min = 48.dp).hoverable(pointer).pointerHoverIcon(PointerIcon.Hand).clickable(pointer, indication = null) { state.openTab(page, tab) }) {
                        Text(tab.title, Modifier.align(Alignment.Center), if (on) colors.onBackground else colors.onSurfaceVariant, style = type.titleMedium, maxLines = 1)
                        if (on || hovered) Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(2.dp).background(if (on) colors.onBackground else colors.onSurfaceVariant, RoundedCornerShape(1.dp)))
                    }
                }
                if (channel.search != null) ChannelSearch(page, state)
            }
        }
        HorizontalDivider(color = colors.onBackground.copy(alpha = 0.2f))
    }
}

@Composable
private fun ChannelSearch(page: Screen.ChannelPage, state: AppState) {
    val colors = MaterialTheme.colorScheme
    var text by remember(page) { mutableStateOf(page.query) }
    val focus = remember { FocusRequester() }
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton({ if (page.searching) state.searchChannel(page, text) else page.searching = true }, Modifier.size(40.dp)) { Icon(SearchIcon, "Search in this channel") }
        if (!page.searching) return@Row
        // Only a click asks for the keyboard. A new list below must not take it once more.
        LaunchedEffect(Unit) { if (page.found == null) runCatching { focus.requestFocus() } }
        BasicTextField(
            text, { text = it }, Modifier.width(153.dp).focusRequester(focus).onPreviewKeyEvent {
                val enter = it.type == KeyEventType.KeyDown && (it.key == Key.Enter || it.key == Key.NumPadEnter)
                if (enter) state.searchChannel(page, text)
                enter
            },
            singleLine = true, textStyle = MaterialTheme.typography.bodyMedium.copy(color = colors.onBackground), cursorBrush = SolidColor(colors.onBackground),
            decorationBox = { field ->
                Column {
                    Box(Modifier.padding(vertical = 4.dp)) {
                        if (text.isEmpty()) Text("Search", color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                        field()
                    }
                    HorizontalDivider(color = colors.onBackground)
                }
            },
        )
    }
}

/** What YouTube opens behind "...more". */
@Composable
private fun AboutDialog(page: Screen.ChannelPage, channel: Channel, state: AppState) {
    val close = { page.showsAbout = false }
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val about = page.about
    WideDialog(close) {
        CompositionLocalProvider(LocalContentColor provides colors.onSurface) {
            Column(Modifier.width(554.dp).heightIn(max = 570.dp).clip(RoundedCornerShape(12.dp)).background(colors.surfaceContainerLow).padding(start = 24.dp, end = 12.dp, top = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(channel.summary.name, Modifier.weight(1f), style = type.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    IconButton(close, Modifier.size(40.dp)) { Icon(Icons.Default.Close, "Close") }
                }
                Column(Modifier.verticalScroll(rememberScrollState()).padding(end = 12.dp, bottom = 24.dp)) {
                    @Composable
                    fun title(text: String) = Text(text, Modifier.padding(top = 20.dp, bottom = 12.dp), style = type.titleLarge)
                    val open = { url: String -> close(); state.openLink(url) }
                    val description = about?.description ?: channel.summary.description
                    if (description.isNotBlank()) {
                        title("Description")
                        SelectionContainer { Text(linkedText(description, open) {}, style = type.bodyMedium) }
                    }
                    if (!about?.links.isNullOrEmpty()) title("Links")
                    about?.links?.forEach { link ->
                        Row(Modifier.fillMaxWidth().clickableRow { open(link.url) }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            AsyncImage(link.iconUrl, null, Modifier.size(24.dp).clip(CircleShape))
                            Column(Modifier.padding(start = 16.dp)) {
                                Text(link.title, style = type.titleSmall, maxLines = 1)
                                Text(link.address, color = linkColor(), style = type.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                    title("More info")
                    @Composable
                    fun line(icon: ImageVector, text: String?) {
                        if (text != null) Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(icon, null, Modifier.size(24.dp))
                            SelectionContainer { Text(text, Modifier.padding(start = 16.dp), style = type.bodyMedium) }
                        }
                    }
                    line(Icons.Outlined.Language, about?.address ?: channel.summary.handle?.let { "www.youtube.com/$it" })
                    line(Icons.Outlined.Public, about?.country)
                    line(Icons.Outlined.Info, about?.joined)
                    line(PeopleIcon, about?.subscribers ?: channel.summary.subscribers?.let { "${formatSubscribers(it)} subscribers" })
                    line(VideosIcon, about?.videos)
                    line(Icons.AutoMirrored.Outlined.TrendingUp, about?.views)
                }
            }
        }
    }
}

@Composable
fun SubscribeButton(channelId: String, state: AppState) {
    val colors = MaterialTheme.colorScheme
    val subscribed = state.subscriptions[channelId] == true
    if (subscribed) {
        // A bell with a menu, so that one stray click does not end the subscription.
        var open by remember { mutableStateOf(false) }
        Box {
            Row(
                Modifier.size(92.dp, 40.dp).clip(CircleShape).background(colors.surfaceVariant).clickable(role = Role.Button) { open = true }.semantics { contentDescription = "Subscribed" },
                Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.Notifications, null)
                Icon(Icons.Default.KeyboardArrowDown, null)
            }
            DropdownMenu(open, { open = false }, shape = RoundedCornerShape(12.dp)) {
                MenuEntry("Unsubscribe", Icons.Outlined.PersonRemove) {
                    open = false
                    state.toggleSubscription(channelId)
                }
            }
        }
        return
    }
    PillButton(
        "Subscribe", { state.toggleSubscription(channelId) },
        background = LocalSkin.current?.strong ?: colors.onBackground, content = LocalSkin.current?.onStrong ?: colors.background,
    )
}

@Composable
fun PillButton(
    text: String,
    onClick: () -> Unit,
    background: Color = MaterialTheme.colorScheme.surfaceVariant,
    content: Color = MaterialTheme.colorScheme.onBackground,
    height: Dp = 40.dp,
    outlined: Boolean = false,
    icon: (@Composable () -> Unit)? = null,
) {
    Row(
        Modifier.height(height).clip(LocalSkin.current?.buttonShape ?: CircleShape).background(background).then(if (background == MaterialTheme.colorScheme.surfaceVariant) Modifier.skinEdge(LocalSkin.current?.buttonShape ?: CircleShape) else Modifier).then(if (outlined) Modifier.border(1.dp, content.copy(alpha = 0.2f), CircleShape) else Modifier).clickable(onClick = onClick).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (icon != null) CompositionLocalProvider(LocalContentColor provides content) { icon() }
        if (text.isNotEmpty()) Text(text, color = content, style = MaterialTheme.typography.labelLarge, maxLines = 1)
    }
}
