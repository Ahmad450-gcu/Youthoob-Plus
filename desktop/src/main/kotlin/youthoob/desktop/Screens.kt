package youthoob.desktop

import youthoob.core.HomeTopic
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.ChevronLeft
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.LocalScrollbarStyle
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import youthoob.core.Feed
import youthoob.core.PlaylistSummary
import youthoob.core.SearchKind
import youthoob.core.Skip
import youthoob.core.SponsorBlock
import youthoob.core.VideoSummary

val Qualities = listOf(2160, 1440, 1080, 720, 480, 360, 240, 144)

private val Topics = listOf(Feed.HOME, Feed.MUSIC, Feed.GAMING, Feed.NEWS, Feed.SPORTS, Feed.LIVE, Feed.PODCASTS)

@Composable
fun VideoListScreen(list: Screen.VideoList, state: AppState) {
    val feed = (list as? Screen.FeedPage)?.feed
    if (feed?.needsAccount == true && !state.signedIn) return SignInPrompt(feed.title, state)
    if (list is Screen.Playlists && !state.signedIn) return SignInPrompt("Playlists", state)
    LaunchedEffect(list) { if (list.isEmpty && list.error == null) state.loadMore(list) }

    if (list is Screen.PlaylistPage) return PlaylistScreen(list, list.playlist, state)
    if (feed != null && feed.isPlaylist) return PlaylistScreen(list, PlaylistSummary(if (feed == Feed.LIKED) "LL" else "WL", feed.title), state)
    val simple = state.settings.current.layout == LayoutChoice.SIMPLE
    Column(Modifier.fillMaxSize()) {
        when {
            // Without the side menu, the chips are the only way to reach every feed.
            simple && feed != null -> TopicChips(Feed.entries, feed, state)
            feed in Topics || list is Screen.TopicPage -> HomeChips(feed, (list as? Screen.TopicPage)?.topic, state)
        }
        if (list is Screen.Results) Chips(SearchKind.entries, list.kind, { it.title }) { state.changeKind(list, it) }
        val notice = list.notice
        if (notice != null && list.videos.isNotEmpty()) {
            Text(
                "$notice\nUntil then, here are popular videos.", Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        val title = when {
            list is Screen.Playlists -> "Playlists"
            simple || feed in Topics || list is Screen.TopicPage -> null
            else -> feed?.title
        }
        val header: (@Composable () -> Unit)? = title?.let {
            {
                Row(Modifier.padding(top = 16.dp, bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(it, Modifier.weight(1f), style = MaterialTheme.typography.headlineLarge)
                    if (list is Screen.Playlists && state.signedIn) NewPlaylistButton(state, null)
                }
            }
        }
        if (feed == Feed.HOME && !simple) LaunchedEffect(Unit) { state.loadShelf() }
        // After the videos, which matter more.
        val filled = feed == Feed.HOME && list.videos.isNotEmpty()
        LaunchedEffect(filled) { if (filled) state.loadTopics() }
        VideoGrid(list, state, asRows = !simple && (list is Screen.Results || feed == Feed.HISTORY), header = header, shelf = if (feed == Feed.HOME && !simple) state.shelf else emptyList())
    }
}

/** A playlist as YouTube shows it: what it is on the left, its videos on the right. */
@Composable
private fun PlaylistScreen(list: Screen.VideoList, playlist: PlaylistSummary, state: AppState) {
    val first = list.videos.firstOrNull()
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    @Composable
    fun about(modifier: Modifier, picture: Boolean) = Column(
        modifier.clip(RoundedCornerShape(16.dp))
            .background(Brush.verticalGradient(listOf(MaterialTheme.colorScheme.onBackground.copy(alpha = 0.22f), MaterialTheme.colorScheme.onBackground.copy(alpha = 0.06f)))).padding(24.dp),
        Arrangement.spacedBy(12.dp),
    ) {
        if (picture) {
            AsyncImage(
                first?.thumbnailUrl ?: playlist.thumbnailUrl, null,
                Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant), contentScale = ContentScale.Crop,
            )
        }
        Text(playlist.title, style = MaterialTheme.typography.headlineMedium, fontSize = 28.sp, lineHeight = 38.sp)
        if (playlist.channel.isNotEmpty()) Text(playlist.channel, style = MaterialTheme.typography.titleSmall)
        val count = playlist.videoCount ?: list.videos.size.toLong().takeIf { list.next == null && list.started }
        count?.let { Text(if (it == 1L) "1 video" else "$it videos", color = muted, style = MaterialTheme.typography.bodySmall) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val colors = MaterialTheme.colorScheme
            PillButton("Play all", { if (first != null) state.openVideo(first.id, first) }, colors.onBackground, colors.background) { Icon(Icons.Default.PlayArrow, null, tint = colors.background) }
            PillButton("Shuffle", { state.shuffle(list) }, colors.onBackground.copy(alpha = 0.12f)) { Icon(Icons.Default.Shuffle, null) }
        }
        if (playlist.isOwn && playlist.id !in listOf("WL", "LL")) DeletePlaylistButton(playlist, state)
    }
    // Liked videos are liked ones, so they leave the list by taking the like back.
    fun remove(video: VideoSummary): (() -> Unit)? = if (list is Screen.PlaylistPage && playlist.isOwn && playlist.id != "LL") ({ state.removeFromPlaylist(list, video) }) else null
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth > 900.dp
        Row(Modifier.fillMaxSize().padding(start = 24.dp, top = 16.dp)) {
            if (wide) about(Modifier.width(360.dp).fillMaxHeight().padding(bottom = 16.dp), picture = true)
            VideoGrid(list, state, asRows = true, header = { if (!wide) about(Modifier.fillMaxWidth(), picture = false) }, row = { index, video ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${index + 1}", Modifier.width(32.dp), muted, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
                    VideoRow(video, state, 160.dp, remove(video))
                }
            })
        }
    }
}

/** History, playlists, and saved videos in rows, like YouTube's "You" page. */
@Composable
fun YouScreen(page: Screen.You, state: AppState) {
    if (!state.signedIn) return SignInPrompt("You", state)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 16.dp), Arrangement.spacedBy(8.dp)) {
        Row(Modifier.padding(bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.AccountCircle, null, Modifier.size(100.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(16.dp))
            Text(state.commentName ?: "Your lists", style = MaterialTheme.typography.headlineLarge)
        }
        YouRow("History", page.history, state) { state.openFeed(Feed.HISTORY) }
        YouRow("Playlists", page.playlists, state, state::openPlaylists)
        YouRow("Watch later", page.watchLater, state) { state.openFeed(Feed.WATCH_LATER) }
        YouRow("Liked videos", page.liked, state) { state.openFeed(Feed.LIKED) }
    }
}

@Composable
private fun YouRow(title: String, list: Screen.VideoList, state: AppState, onOpen: () -> Unit) {
    LaunchedEffect(list) { if (list.isEmpty && list.error == null) state.loadMore(list) }
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
        PillButton("View all", onOpen, Color.Transparent)
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val fitting = (maxWidth / 240.dp).toInt().coerceAtLeast(1)
        if (list.isEmpty) return@BoxWithConstraints Text(list.error ?: if (list.loading || !list.started) "Loading..." else "Nothing here yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            val shown = if (list.playlists.isNotEmpty()) list.playlists.take(fitting).size else list.videos.take(fitting).size
            list.playlists.take(fitting).forEach { Box(Modifier.weight(1f)) { PlaylistCard(it, state) } }
            if (list.playlists.isEmpty()) list.videos.take(fitting).forEach { key(it.id) { Box(Modifier.weight(1f)) { VideoCard(it, state) } } }
            repeat(fitting - shown) { Spacer(Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun TopicChips(feeds: List<Feed>, selected: Feed?, state: AppState) =
    Chips(feeds, selected, { if (it == Feed.HOME) "All" else it.title }, onPick = state::openFeed)

/** "All", then what YouTube picked for the user, then the subjects that everybody has. */
@Composable
private fun HomeChips(feed: Feed?, topic: HomeTopic?, state: AppState) {
    val own = state.topics.toList()
    val names = own.mapTo(HashSet()) { it.title }
    val (last, first) = own.partition { it.title == "Recently uploaded" }
    val options: List<Any> = listOf(Feed.HOME) + first + Topics.drop(1).filter { it.title !in names } + last
    Chips(options, topic?.let { open -> own.find { it.title == open.title } } ?: feed, { if (it is HomeTopic) it.title else if (it == Feed.HOME) "All" else (it as Feed).title }) {
        if (it is HomeTopic) state.openTopic(it) else state.openFeed(it as Feed)
    }
}

@Composable
fun <T> Chips(options: List<T>, selected: T?, name: (T) -> String, modifier: Modifier? = null, onPick: (T) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val row = rememberLazyListState()
    val scope = rememberCoroutineScope()
    Box(Modifier.fillMaxWidth()) {
        LazyRow(
            Modifier.fillMaxWidth(), row, contentPadding = PaddingValues(horizontal = if (modifier == null) 24.dp else 0.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(options) { option ->
                val on = option == selected
                Text(
                    name(option),
                    Modifier.clip(RoundedCornerShape(8.dp)).background(if (on) colors.onBackground else colors.surfaceVariant)
                        .clickableRow { onPick(option) }.height(32.dp).padding(horizontal = 12.dp).wrapContentHeight(),
                    color = if (on) colors.background else colors.onBackground,
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
        /** The arrow at an end that has more buttons, on a background that they fade into. */
        @Composable
        fun arrow(name: String, icon: ImageVector, end: Alignment, fade: List<Color>, by: Int) = Box(
            Modifier.align(end).width(64.dp).height(56.dp).background(Brush.horizontalGradient(fade)), end,
        ) {
            IconButton({ scope.launch { row.animateScrollBy(by * row.layoutInfo.viewportSize.width * 0.6f) } }, Modifier.size(40.dp)) { Icon(icon, name) }
        }
        val solid = colors.background
        if (row.canScrollBackward) arrow("Earlier topics", Icons.Default.ChevronLeft, Alignment.CenterStart, listOf(solid, solid, solid.copy(alpha = 0f)), -1)
        if (row.canScrollForward) arrow("More topics", Icons.Default.ChevronRight, Alignment.CenterEnd, listOf(solid.copy(alpha = 0f), solid, solid), 1)
    }
}

/**
 * [header] scrolls with the list and stays while it loads. [shelf] is a row of Shorts to show even when the list has none.
 * [row] draws a video when the list is not a grid.
 */
@Composable
fun VideoGrid(
    list: Screen.VideoList, state: AppState, asRows: Boolean, shelf: List<VideoSummary> = emptyList(),
    row: (@Composable (Int, VideoSummary) -> Unit)? = null, header: (@Composable () -> Unit)? = null,
) {
    val hideShorts = state.settings.current.hideShorts
    val all = list.videos
    val shown by remember(list, hideShorts) { derivedStateOf { all.filter { !hideShorts || !it.isShort } } }
    val nearEnd by remember(list) {
        derivedStateOf {
            val last = list.scroll.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            last >= list.scroll.layoutInfo.totalItemsCount - 6
        }
    }
    LaunchedEffect(nearEnd, list.videos.size, list.channels.size, list.playlists.size) {
        if (nearEnd && !list.isEmpty && list.error == null) state.loadMore(list)
    }

    val simple = state.settings.current.layout == LayoutChoice.SIMPLE
    val empty = shown.isEmpty() && list.channels.isEmpty() && list.playlists.isEmpty()
    val waiting = empty && list.error == null && (list.loading || !list.started)
    if (empty && header == null && !waiting) return Centered { ListStatus(list, state) }
    val onlyShorts = row == null && remember(shown) { shown.isNotEmpty() && shown.all { it.isShort } }
    // Shorts between other videos get a row of their own, as on YouTube. A list with an order of its own keeps it.
    val grouped = !simple && !onlyShorts && row == null
    val shorts = remember(shown, grouped, shelf.size, hideShorts) { if (grouped) (shown.filter { it.isShort } + if (hideShorts) emptyList() else shelf).distinctBy { it.id } else emptyList() }
    val videos = remember(shown, grouped) { if (grouped) shown.filter { !it.isShort } else shown }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val gap = 16.dp
        val side = 24.dp
        val widest = if (list is Screen.TabList) 1070.dp + side * 2 else maxWidth
        val space = minOf(maxWidth, widest) - side * 2
        val cardWidth = if (onlyShorts) 195.dp else if (simple) 270.dp else 300.dp
        val rows = asRows && list.playlists.isEmpty() && !onlyShorts
        val columns = if (rows) 1 else columnsIn(space, cardWidth, gap)
        // youtube.com shows two rows of videos before the Shorts, and one to people it does not know.
        val beforeShelf = if (rows) 3 else if (state.signedIn && (list as? Screen.FeedPage)?.feed == Feed.HOME) columns * 2 else columns
        // The cards of youtube.com carry their own space below them.
        val cards = !rows && !simple && !onlyShorts && list.playlists.isEmpty()
        LazyVerticalGrid(
            GridCells.Fixed(columns), Modifier.fillMaxSize(), list.scroll,
            contentPadding = PaddingValues(horizontal = maxOf(side, (maxWidth - widest) / 2 + side), vertical = if (cards && header == null) 24.dp else 8.dp),
            horizontalArrangement = Arrangement.spacedBy(gap),
            verticalArrangement = Arrangement.spacedBy(if (cards) 0.dp else if (simple) 8.dp else 16.dp),
        ) {
            if (header != null) item(span = { GridItemSpan(maxLineSpan) }) { header() }
            if (waiting) items(columns * 3, contentType = { "loading" }) { LoadingCard() }
            items(list.channels, key = { "channel ${it.id}" }, span = { GridItemSpan(maxLineSpan) }) { ChannelRow(it, state) }
            items(list.playlists, key = { "playlist ${it.id}" }) { PlaylistCard(it, state) }
            fun videos(from: Int, to: Int) = items(to - from, key = { videos[from + it].id }, contentType = { "video" }) { index ->
                val video = videos[from + index]
                when {
                    row != null -> row(from + index, video)
                    onlyShorts -> ShortCard(video, state, videos)
                    rows -> SearchResult(video, state)
                    else -> VideoCard(video, state)
                }
            }
            val split = minOf(beforeShelf, videos.size)
            videos(0, split)
            // Waits for the videos above it, so that it does not move down once they come.
            if (shorts.isNotEmpty() && !empty && (videos.size >= beforeShelf || list.next == null)) item(key = "shorts", contentType = "shorts", span = { GridItemSpan(maxLineSpan) }) { ShortsShelf(shorts, state, menu = shelf.isNotEmpty()) }
            videos(split, videos.size)
            item(span = { GridItemSpan(maxLineSpan) }) {
                Box(Modifier.fillMaxWidth().padding(16.dp), Alignment.Center) { if (!waiting && (empty || list.loading || list.error != null)) ListStatus(list, state) }
            }
        }
        VerticalScrollbar(rememberScrollbarAdapter(list.scroll), Modifier.align(Alignment.CenterEnd).fillMaxHeight(), style = scrollbarStyle())
    }
}

/** As many cards side by side as fit without getting narrower than [card]. */
internal fun columnsIn(space: Dp, card: Dp, gap: Dp) = ((space + gap) / (card + gap)).toInt().coerceAtLeast(1)

@Composable
private fun ListStatus(list: Screen.VideoList, state: AppState) {
    val error = list.error
    when {
        list.loading -> CircularProgressIndicator()
        error != null -> ErrorMessage(error) { state.loadMore(list) }
        list is Screen.Results -> Text("Nothing found for “${list.query}”.")
        else -> Text(list.notice ?: "Nothing here yet.", Modifier.widthIn(max = 480.dp), textAlign = TextAlign.Center)
    }
}

@Composable
fun scrollbarStyle() = LocalScrollbarStyle.current.copy(
    unhoverColor = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.25f),
    hoverColor = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f),
)

@Composable
fun ErrorMessage(message: String, onOpenOutside: (() -> Unit)? = null, onRetry: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(message, Modifier.widthIn(max = 480.dp), textAlign = TextAlign.Center)
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onRetry) { Text("Try again") }
            onOpenOutside?.let { OutlinedButton(it) { Text("Open on youtube.com") } }
        }
    }
}

@Composable
fun Centered(content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxSize(), Arrangement.Center, Alignment.CenterHorizontally,
    ) { content() }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(state: AppState) {
    val store = state.settings
    val settings = store.current
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(32.dp).widthIn(max = 720.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Settings", style = MaterialTheme.typography.headlineMedium)

        SectionTitle("Google account")
        if (state.signedIn) {
            Text("Signed in. Home, Subscriptions, and your lists come from your YouTube account.")
            SwitchRow(
                "Tell YouTube what I watch",
                "Adds videos to your YouTube history, so your home feed learns from them.",
                settings.reportWatching,
            ) { on -> store.update { it.copy(reportWatching = on) } }
            OutlinedButton(state::signOut) { Text("Sign out") }
        } else {
            Text("Sign in to see your own YouTube home feed and subscriptions.")
            Button(state::openSignIn) { Text("Sign in") }
        }

        SectionTitle("Comments")
        Text(if (state.commentsReady) "You comment as ${state.commentName ?: "your YouTube channel"}." else "Reading works without a setup. Writing needs a free key from Google, once.")
        OutlinedButton(state::openCommentSetup) { Text(if (state.commentsReady) "Change" else "Set up commenting") }

        SectionTitle("Layout")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LayoutChoice.entries.forEach { layout ->
                FilterChip(settings.layout == layout, { store.update { it.copy(layout = layout) } }, { Text(layout.label) })
            }
        }

        SectionTitle("Theme")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ThemeChoice.entries.forEach { theme ->
                FilterChip(settings.theme == theme, { store.update { it.copy(theme = theme) } }, { Text(theme.label) })
            }
        }

        SwitchRow("Ambient glow", "Lights up the page around a video in the video's colors. Only in the dark themes.", settings.glow) { on ->
            store.update { it.copy(glow = on) }
        }

        SectionTitle("Accent color")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            AccentColors.forEach { (name, rgb) ->
                val color = accentColor(rgb)
                Box(
                    Modifier.size(40.dp).clip(CircleShape).background(color)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                        .clickable(onClickLabel = name) { store.update { it.copy(accent = rgb) } },
                    Alignment.Center,
                ) {
                    if (settings.accent == rgb) Icon(Icons.Default.Check, "$name, selected", tint = Color.Black)
                }
            }
        }

        SectionTitle("Best quality to play")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Qualities.forEach { quality ->
                FilterChip(
                    settings.quality == quality,
                    { store.update { it.copy(quality = quality) } },
                    { Text(qualityLabel(quality)) },
                )
            }
        }

        SectionTitle("Playing")
        SwitchRow("Skip sponsors", "Jumps over paid promotion inside videos, using times that viewers sent to SponsorBlock.", settings.skipSponsors) { on ->
            store.update { it.copy(skipSponsors = on) }
        }
        SwitchRow(
            "Show dislikes", "Estimates from the free project Return YouTube Dislike (returnyoutubedislike.com). It is told which video you open, but nothing about your account.",
            settings.showDislikes,
        ) { on -> store.update { it.copy(showDislikes = on) } }
        SwitchRow("Previews", "Plays a video while the mouse rests on its picture. The sound is off at first.", settings.hoverPreviews) { on ->
            store.update { it.copy(hoverPreviews = on) }
        }
        SwitchRow("Mini player", "Keeps the video playing in the corner when you leave its page.", settings.miniPlayer) { on ->
            store.update { it.copy(miniPlayer = on) }
        }
        SwitchRow("Autoplay", "Starts the next video when one ends.", settings.autoplay) { on -> store.update { it.copy(autoplay = on) } }

        SwitchRow(
            "Keep the backup up to date", "When YouTube changes something, the app opens videos with the free tool yt-dlp. This looks for a new version once a day and installs it.",
            settings.updateBackup,
        ) { on -> store.update { it.copy(updateBackup = on) } }

        SectionTitle("Notifications")
        SwitchRow("New videos", "Shows a Windows message when a channel you subscribe to uploads. Needs a sign-in.", settings.notifyUploads) { on ->
            store.update { it.copy(notifyUploads = on) }
        }
        SwitchRow("Keep running when closed", "Youthoob+ stays next to the clock, so messages still arrive. Quit it from its icon there.", settings.keepRunning) { on ->
            store.update { it.copy(keepRunning = on) }
        }

        SectionTitle("Browsing")
        SwitchRow("Hide Shorts", "Removes Shorts from feeds, search results, and related videos.", settings.hideShorts) { on ->
            store.update { it.copy(hideShorts = on) }
        }
    }
}

@Composable
private fun SwitchRow(title: String, explanation: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.toggleable(on, role = Role.Switch, onValueChange = onChange), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title)
            Text(explanation, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
        Switch(on, onCheckedChange = null)
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, Modifier.padding(top = 12.dp), style = MaterialTheme.typography.titleMedium)
}

fun qualityLabel(quality: Int) = when (quality) {
    2160 -> "4K"
    else -> "${quality}p"
}
