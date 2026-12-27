package youthoob.desktop

import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Home
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Article
import androidx.compose.material.icons.automirrored.outlined.PlaylistPlay
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Podcasts
import androidx.compose.material.icons.outlined.Sensors
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SportsCricket
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material.icons.outlined.WatchLater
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import youthoob.core.ChannelSummary
import youthoob.core.Feed

private val Feed.icon: ImageVector
    get() = when (this) {
        Feed.HOME -> Icons.Outlined.Home
        Feed.SUBSCRIPTIONS -> SubscriptionsIcon
        Feed.HISTORY -> Icons.Outlined.History
        Feed.WATCH_LATER -> Icons.Outlined.WatchLater
        Feed.LIKED -> Icons.Outlined.ThumbUp
        Feed.MUSIC -> Icons.Outlined.MusicNote
        Feed.GAMING -> Icons.Outlined.SportsEsports
        Feed.NEWS -> Icons.AutoMirrored.Outlined.Article
        Feed.SPORTS -> Icons.Outlined.SportsCricket
        Feed.LIVE -> Icons.Outlined.Sensors
        Feed.PODCASTS -> Icons.Outlined.Podcasts
    }

private const val SHORTS_OUTSIDE =
    "M17.77 10.32c-.77-.32-1.2-.5-1.2-.5L18 9.06c1.84-.96 2.53-3.23 1.56-5.06s-3.24-2.53-5.07-1.56L6 6.94c-1.29.68-2.07 2.04-2 3.49.07 1.42.93 2.67 2.22 3.25" +
        ".03.01 1.2.5 1.2.5L6 14.93c-1.83.97-2.53 3.24-1.56 5.07.97 1.83 3.24 2.53 5.07 1.56l8.5-4.5c1.29-.68 2.06-2.04 1.99-3.49-.07-1.42-.94-2.68-2.23-3.25z"
private const val SHORTS_INSIDE =
    "M17.54 16.18l-8.5 4.5c-1.34.71-3.01.2-3.72-1.14-.71-1.34-.2-3.01 1.14-3.72l2.04-1.08v-1.21l-.69-.28-1.11-.46c-.99-.41-1.65-1.35-1.7-2.41-.05-1.06.52-2.06 1.46-2.56" +
        "l8.5-4.5c1.34-.71 3.01-.2 3.72 1.14.71 1.34.2 3.01-1.14 3.72L15.5 9.26v1.21l1.8.74c.99.41 1.65 1.35 1.7 2.41.05 1.06-.52 2.06-1.46 2.56z"
private const val SHORTS_PLAY = "M10 14.65v-5.3L15 12l-5 2.65z"

private fun shortsIcon(name: String, path: String) = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
    .addPath(addPathNodes(path), pathFillType = PathFillType.EvenOdd, fill = SolidColor(Color.Black)).build()

internal fun lineIcon(name: String, lines: String, solid: String? = null, width: Float = 1.6f) = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
    .addPath(addPathNodes(lines), stroke = SolidColor(Color.Black), strokeLineWidth = width, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
    .apply { solid?.let { addPath(addPathNodes(it), fill = SolidColor(Color.Black)) } }.build()

/** A player with the edge of a second one behind it. */
val SubscriptionsIcon: ImageVector by lazy {
    lineIcon("Subscriptions", "M5 3.8h14M4.5 7h15a1.5 1.5 0 0 1 1.5 1.5v10a1.5 1.5 0 0 1-1.5 1.5h-15a1.5 1.5 0 0 1-1.5-1.5v-10a1.5 1.5 0 0 1 1.5-1.5z", "M10 10.6v5.8l5-2.9z")
}

/** Thinner than the one of Material. */
val SearchIcon: ImageVector by lazy { lineIcon("Search", "M11 4a7 7 0 1 0 0 14a7 7 0 1 0 0-14zM16.2 16.2L21 21") }

/** The sign for Shorts in the menu. */
val ShortsIcon: ImageVector by lazy { shortsIcon("Shorts", SHORTS_OUTSIDE + SHORTS_INSIDE + SHORTS_PLAY) }

/** The filled sign above a row of Shorts. */
val ShortsMark: ImageVector by lazy { shortsIcon("Shorts row", SHORTS_OUTSIDE + SHORTS_PLAY) }

/** The menu on the left. [wide] shows names next to the icons, otherwise it is a strip of icons, and [onMore] opens the rest. */
@Composable
fun SideMenu(state: AppState, wide: Boolean, onMore: () -> Unit = {}) {
    val open = (state.screen as? Screen.FeedPage)?.feed
    val shortsShown = !state.settings.current.hideShorts
    if (!wide) {
        Column(Modifier.width(72.dp).fillMaxHeight().padding(12.dp), Arrangement.spacedBy(2.dp)) {
            NarrowEntry("Home", if (open == Feed.HOME) Icons.Filled.Home else Feed.HOME.icon, open == Feed.HOME) { state.openFeed(Feed.HOME) }
            if (shortsShown) NarrowEntry("Shorts", ShortsIcon, state.screen is Screen.Shorts) { state.openShorts() }
            // youtube.com uses this order for people who are signed in, and the other for everybody else.
            @Composable
            fun subscriptions() = NarrowEntry("Subscriptions", SubscriptionsIcon, open == Feed.SUBSCRIPTIONS) { state.openFeed(Feed.SUBSCRIPTIONS) }
            if (!state.signedIn) subscriptions()
            NarrowEntry("You", Icons.Outlined.AccountCircle, state.screen is Screen.You, state::openYou)
            if (state.signedIn) subscriptions()
            NarrowEntry("More", Icons.Default.MoreHoriz, false, onMore)
        }
        return
    }
    Column(
        Modifier.width(240.dp).fillMaxHeight().verticalScroll(rememberScrollState()).padding(start = 12.dp, end = 24.dp, top = 12.dp, bottom = 12.dp),
    ) {
        @Composable
        fun entries(vararg feeds: Feed) = feeds.forEach { feed ->
            WideEntry(feed.title, feed.icon, open == feed) { state.openFeed(feed) }
        }
        entries(Feed.HOME)
        if (shortsShown) WideEntry("Shorts", ShortsIcon, state.screen is Screen.Shorts) { state.openShorts() }
        if (state.channels.isEmpty()) {
            entries(Feed.SUBSCRIPTIONS)
        } else {
            Section("Subscriptions") { state.openFeed(Feed.SUBSCRIPTIONS) }
            var all by remember { mutableStateOf(false) }
            val openChannel = (state.screen as? Screen.ChannelPage)?.channelId
            state.channels.take(if (all) Int.MAX_VALUE else CHANNELS_SHOWN).forEach { channel ->
                key(channel.id) { ChannelEntry(channel, openChannel == channel.id) { state.openChannel(channel.id) } }
            }
            if (state.channels.size > CHANNELS_SHOWN) {
                WideEntry(if (all) "Show less" else "Show more", if (all) Icons.Default.ExpandLess else Icons.Default.ExpandMore, false) { all = !all }
            }
        }
        Section("You", state::openYou)
        entries(Feed.HISTORY)
        WideEntry("Playlists", Icons.AutoMirrored.Outlined.PlaylistPlay, state.screen is Screen.Playlists, state::openPlaylists)
        entries(Feed.WATCH_LATER, Feed.LIKED)
        WideEntry("Downloads", Icons.Outlined.Download, state.screen == Screen.DownloadsPage, state::openDownloads)
        Section("Explore")
        entries(Feed.MUSIC, Feed.GAMING, Feed.NEWS, Feed.SPORTS, Feed.LIVE, Feed.PODCASTS)
        HorizontalDivider(Modifier.padding(vertical = 12.dp), color = MaterialTheme.colorScheme.outlineVariant)
        WideEntry("Settings", Icons.Outlined.Settings, state.screen == Screen.SettingsPage, state::openSettings)
    }
}

/**
 * The menu that opens over the page. The real video would hide it, so the page draws the video meanwhile, as it does while
 * it scrolls. Where that is not possible, the menu gets a window of its own, which takes much longer to appear.
 */
@Composable
fun MenuDrawer(state: AppState, player: PlayerController, onClose: () -> Unit) {
    val open = remember { Animatable(0f) }
    var closing by remember { mutableStateOf(false) }
    var ownWindow by remember { mutableStateOf(false) }
    // Whether it can be seen. It must not start to move before.
    var ready by remember { mutableStateOf(false) }
    DisposableEffect(Unit) {
        player.menuOver = true
        state.closeMenu = { closing = true }
        onDispose {
            player.menuOver = false
            state.closeMenu = null
        }
    }
    LaunchedEffect(Unit) {
        state.endPreview()
        if (state.playing != null) {
            player.lift(whole = true)
            ownWindow = !player.carried
        }
        if (!ownWindow) {
            repeat(FRAMES_TO_DRAW) { withFrameNanos { } }
            ready = true
        }
    }
    LaunchedEffect(ready, closing) {
        if (closing) {
            open.animateTo(0f, tween(150))
            onClose()
        } else if (ready) {
            open.animateTo(1f, tween(200))
        }
    }
    val close = { closing = true }
    if (!ownWindow) return DrawerContent(state, { open.value }, { ready }, close, Modifier.fillMaxSize())
    // A popup may be larger than the app, so it is told the size.
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val whole = Modifier.size(maxWidth, maxHeight)
        Popup(onDismissRequest = close, properties = PopupProperties(focusable = true)) {
            LaunchedEffect(Unit) {
                repeat(FRAMES_TO_DRAW) { withFrameNanos { } }
                ready = true
            }
            DrawerContent(state, { open.value }, { ready }, close, whole)
        }
    }
}

@Composable
private fun DrawerContent(state: AppState, open: () -> Float, ready: () -> Boolean, onClose: () -> Unit, modifier: Modifier) {
    Box(
        modifier.clipToBounds().drawBehind { drawRect(Color.Black, alpha = 0.5f * open()) }
            .clickable(remember { MutableInteractionSource() }, indication = null, onClick = onClose),
    ) {
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
            Column(
                Modifier.graphicsLayer {
                    // Drawing all the icons and words for the first time takes long enough to spoil the movement. So this
                    // happens before, in place but too faint to see.
                    if (ready()) translationX = (open() - 1) * 240.dp.toPx() else alpha = 0.004f
                }.width(240.dp).fillMaxHeight()
                    .background(MaterialTheme.colorScheme.background).clickable(remember { MutableInteractionSource() }, indication = null) {},
            ) {
                Row(Modifier.height(56.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) { MenuAndLogo(state, onClose) }
                SideMenu(state, wide = true)
            }
        }
    }
}

@Composable
private fun Section(title: String, onClick: (() -> Unit)? = null) {
    HorizontalDivider(Modifier.padding(vertical = 12.dp), color = MaterialTheme.colorScheme.outlineVariant)
    Row(
        Modifier.fillMaxWidth().height(40.dp).clip(CircleShape).then(if (onClick != null) Modifier.clickableRow(onClick = onClick) else Modifier).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        if (onClick != null) Icon(Icons.Default.ChevronRight, null, Modifier.padding(start = 4.dp).size(20.dp))
    }
}

private const val CHANNELS_SHOWN = 7
private const val FRAMES_TO_DRAW = 3

@Composable
private fun WideEntry(title: String, icon: ImageVector, selected: Boolean, onClick: () -> Unit) =
    WideEntry(title, selected, onClick) { Icon(icon, null) }

@Composable
private fun ChannelEntry(channel: ChannelSummary, selected: Boolean, onClick: () -> Unit) =
    WideEntry(channel.name, selected, onClick) { ChannelPicture(channel.avatarUrl, channel.name, 24.dp) }

@Composable
private fun WideEntry(title: String, selected: Boolean, onClick: () -> Unit, icon: @Composable () -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(40.dp).clip(CircleShape).background(selectedColor(selected))
            .clickableRow(onClick = onClick).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        icon()
        Spacer(Modifier.width(24.dp))
        Text(
            title, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
            fontWeight = if (selected) FontWeight.Medium else null,
        )
    }
}

@Composable
private fun NarrowEntry(title: String, icon: ImageVector, selected: Boolean, onClick: () -> Unit) {
    Box(Modifier.size(48.dp, 40.dp).clip(CircleShape).background(selectedColor(selected)).clickableRow(onClick = onClick), Alignment.Center) {
        Icon(icon, title)
    }
}

@Composable
private fun selectedColor(selected: Boolean) = if (selected) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent
