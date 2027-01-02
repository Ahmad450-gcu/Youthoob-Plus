package youthoob.desktop

import youthoob.shared.WebsiteOffer
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.ExpandLess
import youthoob.shared.ColorChoice
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material3.TextButton
import youthoob.shared.PictureSize
import youthoob.shared.TextSize
import youthoob.shared.MovingLights
import youthoob.shared.chipText
import youthoob.shared.chip
import youthoob.shared.skinPanel
import youthoob.shared.LookTile
import youthoob.shared.GlassEffects
import youthoob.shared.fadesAtEnds
import youthoob.shared.skinEdge
import youthoob.shared.LocalSkin
import youthoob.shared.MadeBy
import youthoob.shared.AppUpdates
import androidx.compose.ui.layout.layout
import youthoob.core.ChannelTab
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
import androidx.compose.foundation.layout.wrapContentWidth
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

    if (list is Screen.PlaylistPage) return PlaylistScreen(list, list.playlist?.let { it.copy(isOwn = list.opened.isOwn, title = it.title.ifEmpty { list.opened.title }) } ?: list.opened, state)
    if (feed != null && feed.isPlaylist) return PlaylistScreen(list, PlaylistSummary(if (feed == Feed.LIKED) "LL" else "WL", feed.title), state)
    val simple = state.settings.current.layout == LayoutChoice.SIMPLE
    Column(Modifier.fillMaxSize()) {
        when {
            // Without the side menu, the chips are the only way to reach every feed.
            simple && feed != null -> TopicChips(Feed.entries, feed, state)
            feed in Topics || list is Screen.TopicPage -> HomeChips(feed, (list as? Screen.TopicPage)?.topic, state)
        }
        if (feed == Feed.HOME && state.signedIn && state.websiteSignedIn == false && state.settings.current.offersWebsite)
            WebsiteOffer(state::signInToWebsite, { state.settings.update { it.copy(offersWebsite = false) } }, Modifier.padding(horizontal = 24.dp, vertical = 8.dp).widthIn(max = 720.dp))
        if (list is Screen.Results) SearchBarBelow(list, state)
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
fun <T> Chips(options: List<T>, selected: T?, name: (T) -> String, start: Dp = 24.dp, onPick: (T) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val row = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val skin = LocalSkin.current
    // In Glass they share one strip, which is only as long as they need.
    val strip = skin?.floats == true
    Box(if (strip) Modifier.padding(start = start, end = start, top = 8.dp, bottom = 12.dp).wrapContentWidth(Alignment.Start).skinPanel(20.dp).clip(CircleShape) else Modifier.fillMaxWidth()) {
        LazyRow(
            (if (strip) Modifier else Modifier.fillMaxWidth()).then(if (skin == null) Modifier else Modifier.fadesAtEnds({ row.canScrollBackward }, { row.canScrollForward }, 80.dp)), row, contentPadding = if (strip) PaddingValues(4.dp) else PaddingValues(horizontal = start, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(if (strip) 2.dp else 8.dp),
        ) {
            items(options) { option ->
                val on = option == selected
                Text(
                    name(option),
                    Modifier.chip(on, colors.surfaceVariant, colors.onBackground, strip)
                        .clickableRow { onPick(option) }.height(32.dp).padding(horizontal = if (strip) 14.dp else 12.dp).wrapContentHeight(),
                    color = chipText(on, colors.onBackground, colors.background),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
        /** The arrow at an end that has more buttons, on a background that they fade into. */
        @Composable
        fun arrow(name: String, icon: ImageVector, end: Alignment, fade: List<Color>, by: Int) = Box(
            Modifier.align(end).width(64.dp).height(if (strip) 40.dp else 56.dp).then(if (skin == null) Modifier.background(Brush.horizontalGradient(fade)) else Modifier), end,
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
    row: (@Composable (Int, VideoSummary) -> Unit)? = null, rowGap: Dp = 16.dp, sticky: (@Composable () -> Unit)? = null, above: (@Composable () -> Unit)? = null, header: (@Composable () -> Unit)? = null,
) {
    val tab = list as? Screen.TabList
    val hideShorts = state.settings.current.hideShorts
    val all = list.videos
    val shown by remember(list, hideShorts) { derivedStateOf { all.filter { !hideShorts || !it.isShort } } }
    val nearEnd by remember(list) {
        derivedStateOf {
            val last = list.scroll.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            last >= list.scroll.layoutInfo.totalItemsCount - 6
        }
    }
    LaunchedEffect(nearEnd, list.videos.size, list.channels.size, list.playlists.size, list.entries.size) {
        if (nearEnd && !list.isEmpty && list.error == null) state.loadMore(list)
    }

    val simple = state.settings.current.layout == LayoutChoice.SIMPLE
    val mixed = list.entries.isNotEmpty()
    val empty = shown.isEmpty() && list.channels.isEmpty() && list.playlists.isEmpty() && !mixed
    val waiting = empty && list.error == null && (list.loading || !list.started)
    if (empty && header == null && !waiting) return Centered { ListStatus(list, state) }
    val onlyShorts = row == null && remember(shown) { shown.isNotEmpty() && shown.all { it.isShort } }
    // Shorts between other videos get a row of their own, as on YouTube. A list with an order of its own keeps it.
    val grouped = !simple && !onlyShorts && row == null && !mixed
    val shorts = remember(shown, grouped, shelf.size, hideShorts) { if (grouped) (shown.filter { it.isShort } + if (hideShorts) emptyList() else shelf).distinctBy { it.id } else emptyList() }
    val cinemaHome = inCinema() && (list as? Screen.FeedPage)?.feed == Feed.HOME
    val poster = if (cinemaHome) shown.firstOrNull { !it.isShort } else null
    val videos = remember(shown, grouped, poster?.id) { shown.filter { (!grouped || !it.isShort) && it.id != poster?.id } }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val smallLists = tab != null && list.playlists.isNotEmpty() && tab.tab == ChannelTab.PLAYLISTS
        val shortsTab = tab?.tab == ChannelTab.SHORTS
        val gap = if (smallLists) 8.dp else if (shortsTab) 4.dp else cardGap()
        // The website keeps room for its scrollbar on these pages.
        val scrollbar = if (tab != null || list is Screen.Results) SCROLLBAR else 0.dp
        val place = channelPlace(maxWidth)
        val left = if (tab != null) place.start + (if (shortsTab) 16.dp else 0.dp) else 24.dp
        val space = if (tab == null) maxWidth - 48.dp - scrollbar else if (smallLists || mixed) place.width else if (shortsTab) place.width - 32.dp else place.width - 16.dp
        val cardWidth = if (onlyShorts) 195.dp else if (smallLists) 200.dp else if (simple) 270.dp else if (cinemaHome) state.settings.current.pictureSize.cardWidth() else 300.dp
        val rows = (asRows && list.playlists.isEmpty() && !onlyShorts) || mixed
        val columns = if (rows) 1 else columnsIn(space, cardWidth, gap)
        // youtube.com shows two rows of videos before the Shorts, and one to people it does not know.
        val beforeShelf = if (rows) 3 else if (state.signedIn && (list as? Screen.FeedPage)?.feed == Feed.HOME) columns * 2 else columns
        // The cards of youtube.com carry their own space below them.
        val cards = !rows && !simple && !onlyShorts && list.playlists.isEmpty()
        LazyVerticalGrid(
            GridCells.Fixed(columns), Modifier.fillMaxSize(), list.scroll,
            contentPadding = PaddingValues(left, if (tab != null) 0.dp else if (poster != null) 0.dp else if (cards && header == null) 24.dp else 8.dp, maxWidth - left - space, 8.dp),
            horizontalArrangement = Arrangement.spacedBy(gap),
            verticalArrangement = Arrangement.spacedBy(if (tab != null || cards) 0.dp else if (rows) rowGap + (cardGap() - 16.dp) else if (simple) 8.dp else 16.dp),
        ) {
            if (poster != null) item(key = "poster", span = { GridItemSpan(maxLineSpan) }) {
                val right = maxWidth - left - space
                Column {
                    Box(Modifier.wider(left, right)) { Poster(poster, state) }
                    Text("For you", Modifier.padding(top = 10.dp, bottom = 14.dp), style = MaterialTheme.typography.titleLarge)
                }
            }
            if (header != null) item(key = "header", span = { GridItemSpan(maxLineSpan) }) { if (tab == null) header() else Box(Modifier.wider(left, maxWidth - left - space)) { header() } }
            if (sticky != null) stickyHeader(key = "sticky") { Box(Modifier.wider(left, maxWidth - left - space)) { sticky() } }
            if (tab != null) item(key = "above", span = { GridItemSpan(maxLineSpan) }) { if (above != null) above() else Spacer(Modifier.height(18.dp)) }
            if (mixed) {
                items(list.entries, key = { it.key }, span = { GridItemSpan(maxLineSpan) }, contentType = { it::class }) { EntryRow(it, list, state, hideShorts) }
            }
            if (waiting && tab?.tab != ChannelTab.POSTS) items(columns * 3, contentType = { "loading" }) { LoadingCard() }
            if (!mixed) items(list.channels, key = { "channel ${it.id}" }, span = { GridItemSpan(maxLineSpan) }) { ChannelRow(it, state) }
            if (!mixed) items(list.playlists, key = { "playlist ${it.id}" }) { PlaylistCard(it, state, small = smallLists, modifier = if (smallLists) Modifier.padding(bottom = 24.dp) else Modifier) }
            fun videos(from: Int, to: Int) = items(to - from, key = { videos[from + it].id }, contentType = { "video" }) { index ->
                val video = videos[from + index]
                when {
                    row != null -> row(from + index, video)
                    onlyShorts -> ShortCard(video, state, videos)
                    rows -> SearchResult(video, state)
                    else -> VideoCard(video, state)
                }
            }
            val split = if (mixed) 0 else minOf(beforeShelf, videos.size)
            videos(0, split)
            // Waits for the videos above it, so that it does not move down once they come.
            if (!mixed && shorts.isNotEmpty() && !empty && (videos.size >= beforeShelf || list.next == null)) item(key = "shorts", contentType = "shorts", span = { GridItemSpan(maxLineSpan) }) { ShortsShelf(shorts, state, menu = shelf.isNotEmpty()) }
            if (!mixed) videos(split, videos.size)
            item(span = { GridItemSpan(maxLineSpan) }) {
                Box(Modifier.fillMaxWidth().padding(16.dp), Alignment.Center) { if (!waiting && (empty || list.loading || list.error != null)) ListStatus(list, state) }
            }
        }
        VerticalScrollbar(rememberScrollbarAdapter(list.scroll), Modifier.align(Alignment.CenterEnd).fillMaxHeight(), style = scrollbarStyle())
    }
}

internal val SCROLLBAR = 15.dp

/** Where the lists of a channel start, and how wide they are. The heading is 10 dp further in on both sides. */
internal class ChannelPlace(val start: Dp, val width: Dp)

internal fun channelPlace(all: Dp): ChannelPlace {
    val width = minOf(1090.dp, all - SCROLLBAR - 48.dp)
    return ChannelPlace((all - SCROLLBAR - width) / 2, width)
}

/** Lets something reach the edges of the page, although the list around it does not. */
private fun Modifier.wider(start: Dp, end: Dp) = layout { measurable, constraints ->
    val width = constraints.maxWidth + start.roundToPx() + end.roundToPx()
    val placed = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
    layout(constraints.maxWidth, placed.height) { placed.place(-start.roundToPx(), 0) }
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
fun ErrorMessage(message: String, onOpenOutside: (() -> Unit)? = null, onSignIn: (() -> Unit)? = null, onRetry: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(message, Modifier.widthIn(max = 480.dp), textAlign = TextAlign.Center)
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            onSignIn?.let { Button(it) { Text("Sign in and play") } }
            if (onSignIn == null) Button(onRetry) { Text("Try again") } else OutlinedButton(onRetry) { Text("Try again") }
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
fun SettingsScreen(state: AppState, updates: AppUpdates? = null) {
    val store = state.settings
    val settings = store.current
    ScrollingPage(Modifier.padding(32.dp).widthIn(max = 720.dp), Arrangement.spacedBy(12.dp)) {
        Text("Settings", style = MaterialTheme.typography.headlineMedium)

        SettingsPart("Google account") {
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
        }

        state.websiteSignedIn?.let { signedIn ->
            SettingsPart("YouTube's website") {
                Text(
                    if (signedIn) "Signed in. Home is the same as on YouTube, and you can write comments and create playlists. When YouTube refuses a video, the app goes on in YouTube's own player, which may show ads."
                    else "Sign in here once to get the same Home as on YouTube, write comments, create playlists, and play videos that YouTube refuses to unknown visitors. You type your password on Google's page, and the app never sees it.",
                )
                if (signedIn) OutlinedButton(state::signOutOfWebsite) { Text("Sign out of the website") } else Button(state::signInToWebsite) { Text("Sign in") }
            }
        }

        if (state.websiteSignedIn == null) SettingsPart("Comments") {
            Text(if (state.commentsReady) "You comment as ${state.commentName ?: "your YouTube channel"}." else "Reading works without a setup. Writing needs a free key from Google, once.")
            OutlinedButton(state::openCommentSetup) { Text(if (state.commentsReady) "Change" else "Set up commenting") }
        }

        SettingsPart("Look") {
            val accent = accentColor(settings.accent)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LayoutChoice.entries.forEach { layout ->
                    val skin = skinOf(settings.copy(layout = layout))
                    LookTile(
                        layout.label, settings.layout == layout, if (layout == LayoutChoice.SIMPLE) Color(0xFF1B1B1B) else Color(0xFF0F0F0F), skin?.ink ?: Color.White, accent, skin, Modifier.width(150.dp),
                    ) { store.update { it.copy(layout = layout) } }
                }
            }
            when (settings.layout) {
                LayoutChoice.YOUTUBE, LayoutChoice.SIMPLE -> Unit
                LayoutChoice.GLASS -> LookOption("Glass effects", GlassEffects.entries, settings.glassEffects, { it.title }, settings.glassEffects.about) { chosen -> store.update { it.copy(glassEffects = chosen) } }
                LayoutChoice.AURORA -> LookOption("Moving lights", MovingLights.entries, settings.movingLights, { it.title }, settings.movingLights.about) { chosen -> store.update { it.copy(movingLights = chosen) } }
                LayoutChoice.PAPER -> LookOption("Text size", TextSize.entries, settings.textSize, { it.title }, "Changes every page") { chosen -> store.update { it.copy(textSize = chosen) } }
                LayoutChoice.CINEMA -> LookOption("Picture size", PictureSize.entries, settings.pictureSize, { it.title }, "How large the pictures are on Home") { chosen -> store.update { it.copy(pictureSize = chosen) } }
            }
        }

        SettingsPart("Theme") {
            if (!settings.layout.hasThemes) Text("${settings.layout.label} is always ${if (settings.layout == LayoutChoice.PAPER) "bright" else "dark"}. The other looks keep the theme you chose for them.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            else FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ThemeChoice.entries.forEach { theme ->
                    FilterChip(settings.theme == theme, { store.update { it.copy(theme = theme) } }, { Text(theme.label) })
                }
            }

            SwitchRow("Ambient glow", "Lights up the page around a video in the video's colors. Only in the dark themes.", if (settings.layout == LayoutChoice.GLASS) settings.glassGlow else settings.glow) { on ->
                store.update { if (it.layout == LayoutChoice.GLASS) it.copy(glassGlow = on) else it.copy(glow = on) }
            }
        }

        SettingsPart("Color") {
            // The two YouTube styles share one color. Every other look keeps the one that was picked for it.
            val layout = settings.layout
            val shared = layout == LayoutChoice.YOUTUBE || layout == LayoutChoice.SIMPLE
            androidx.compose.runtime.key(layout) {
                ColorChoice(if (shared) settings.accent.takeIf { it != Settings().accent } else settings.colors[layout], LocalSkin.current?.ownAccent ?: accentColor(Settings().accent), AccentColors, plain = LocalSkin.current?.plain) { rgb ->
                    store.update {
                        if (shared) it.copy(accent = rgb ?: Settings().accent) else it.copy(colors = if (rgb == null) it.colors - layout else it.colors + (layout to rgb))
                    }
                }
            }
            if (!shared) Text("Only for ${layout.label}. Every look keeps its own color.", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }

        SettingsPart("Best quality to play") {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Qualities.forEach { quality ->
                    FilterChip(
                        settings.quality == quality,
                        { store.update { it.copy(quality = quality) } },
                        { Text(qualityLabel(quality)) },
                    )
                }
            }
        }

        SettingsPart("Playing") {
            SwitchRow("Skip sponsors", "Jumps over paid promotion inside videos. Uses times that viewers sent to SponsorBlock, or finds sponsors by what is said.", settings.skipSponsors) { on ->
                store.update { it.copy(skipSponsors = on) }
            }
            SwitchRow("Skip intros", "Jumps over opening titles that viewers marked in SponsorBlock.", settings.skipIntros) { on -> store.update { it.copy(skipIntros = on) } }
            SwitchRow("Skip reminders", "Jumps over requests to like and subscribe that viewers marked in SponsorBlock.", settings.skipReminders) { on ->
                store.update { it.copy(skipReminders = on) }
            }
            SwitchRow("Honest titles", "Replaces titles that promise too much with ones that viewers wrote for the free project DeArrow (dearrow.ajay.app). Not every video has one.", settings.honestTitles) { on ->
                store.update { it.copy(honestTitles = on) }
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
        }

        SettingsPart("Notifications") {
            SwitchRow("New videos", "Shows a Windows message when a channel you subscribe to uploads. Needs a sign-in.", settings.notifyUploads) { on ->
                store.update { it.copy(notifyUploads = on) }
            }
            SwitchRow("Keep running when closed", "Youthoob+ stays next to the clock, so messages still arrive. Quit it from its icon there.", settings.keepRunning) { on ->
                store.update { it.copy(keepRunning = on) }
            }
        }

        SettingsPart("Browsing") {
            SwitchRow("Hide Shorts", "Removes Shorts from feeds, search results, and related videos.", settings.hideShorts) { on ->
                store.update { it.copy(hideShorts = on) }
            }
            val hidden = state.hiddenChannels.all
            var showHidden by remember { mutableStateOf(false) }
            if (hidden.isNotEmpty()) Row(Modifier.padding(top = 12.dp).widthIn(max = 420.dp).fillMaxWidth().height(44.dp).clip(RoundedCornerShape(8.dp)).clickable(role = Role.DropdownList) { showHidden = !showHidden }.border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(8.dp)).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Hidden channels (${hidden.size})", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                Icon(if (showHidden) Icons.Default.ExpandLess else Icons.Default.ExpandMore, if (showHidden) "Close the list" else "Open the list")
            }
            if (showHidden) for ((id, name) in hidden) Row(Modifier.widthIn(max = 420.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(name, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                TextButton({ state.hiddenChannels.show(id) }) { Text("Show again") }
            }
        }

        if (updates != null) {
            SettingsPart("Version") { VersionRow(updates) }
        }
        MadeBy()
    }
}

/** A choice that only one of the looks has. */
@Composable
private fun <T> LookOption(title: String, options: List<T>, chosen: T, name: (T) -> String, about: String, onPick: (T) -> Unit) {
    Text(title, style = MaterialTheme.typography.titleSmall)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { options.forEach { option -> FilterChip(option == chosen, { onPick(option) }, { Text(name(option)) }) } }
    Text(about, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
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

/** Settings that belong together. Each part is a pane in the other looks, and just goes on below the last one otherwise. */
@Composable
private fun SettingsPart(title: String, content: @Composable () -> Unit) {
    if (LocalSkin.current == null) {
        SectionTitle(title)
        content()
    } else Column(Modifier.fillMaxWidth().skinPanel().padding(start = 20.dp, end = 20.dp, bottom = 16.dp), Arrangement.spacedBy(12.dp)) {
        SectionTitle(title)
        content()
    }
}

fun qualityLabel(quality: Int) = when (quality) {
    2160 -> "4K"
    else -> "${quality}p"
}
