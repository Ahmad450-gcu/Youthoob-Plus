package youthoob.android.ui

import youthoob.shared.WebsiteOffer
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.ExpandLess
import youthoob.shared.ColorChoice
import androidx.compose.material.icons.outlined.VisibilityOff
import youthoob.shared.titleOf
import androidx.compose.material3.TextButton
import youthoob.core.VideoSummary
import youthoob.android.Settings
import youthoob.shared.PictureSize
import youthoob.shared.TextSize
import youthoob.shared.MovingLights
import youthoob.shared.Skin
import youthoob.shared.chipText
import youthoob.shared.chip
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.interaction.MutableInteractionSource
import youthoob.android.LookChoice
import youthoob.shared.coverBackground
import youthoob.shared.pageBackground
import youthoob.shared.glassCircle
import youthoob.shared.skinPanel
import youthoob.shared.skinEdge
import youthoob.shared.GlassEffects
import youthoob.shared.LookTile
import youthoob.shared.LocalSkin
import youthoob.android.PreviewChoice
import youthoob.shared.MadeBy
import youthoob.shared.AppMark
import youthoob.core.ChannelTab
import youthoob.core.VideoOrder
import androidx.compose.material.icons.outlined.Download
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.lerp
import youthoob.shared.SearchIcon
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.NorthWest
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import kotlinx.coroutines.delay
import youthoob.android.AppState
import youthoob.android.Page
import youthoob.android.ThemeChoice
import youthoob.core.ChannelMark
import youthoob.core.Feed
import youthoob.core.formatSubscribers

@Composable
private fun MainBar(state: AppState, title: String? = null, settings: Boolean = false) {
    Row(Modifier.fillMaxWidth().height(48.dp).padding(start = 12.dp, end = if (LocalSkin.current?.floats == true) 8.dp else 0.dp), verticalAlignment = Alignment.CenterVertically) {
        if (title == null) {
            AppMark(29.dp, colorOf(state.settings.current.accent))
            Text(buildAnnotatedString {
                append("Youthoob")
                withStyle(SpanStyle(MaterialTheme.colorScheme.primary)) { append("+") }
            }, Modifier.padding(start = 4.dp), style = MaterialTheme.typography.headlineSmall)
        } else Text(title, style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.weight(1f))
        IconButton({ state.searching = true }) { Icon(SearchIcon, "Search", Modifier.size(24.dp).glassCircle()) }
        if (settings) IconButton({ state.go(Page.Settings) }) { Icon(Icons.Outlined.Settings, "Settings", Modifier.glassCircle()) }
    }
}

@Composable
fun Chip(text: String, chosen: Boolean, inStrip: Boolean = false, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier.height(32.dp).chip(chosen, colors.surfaceVariant, colors.onBackground, inStrip).clickable(onClick = onClick).padding(horizontal = 12.dp),
        Alignment.Center,
    ) { Text(text, color = chipText(chosen, colors.onBackground, colors.background), style = MaterialTheme.typography.labelLarge) }
}

@Composable
fun HomeScreen(page: Page.Home, state: AppState) {
    LaunchedEffect(page) { state.startHome() }
    Column(Modifier.fillMaxSize()) {
        MainBar(state)
        // In Glass they share one strip.
        val strip = LocalSkin.current?.floats == true
        LazyRow(
            if (strip) Modifier.padding(start = 10.dp, end = 10.dp, top = 4.dp, bottom = 10.dp).height(40.dp).skinPanel(20.dp).clip(CircleShape) else Modifier.height(48.dp),
            contentPadding = PaddingValues(horizontal = if (strip) 4.dp else 12.dp), horizontalArrangement = Arrangement.spacedBy(if (strip) 2.dp else 8.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            item { Chip("All", state.topic == null, strip) { state.choose(null) } }
            items(state.topics, key = { it.title }) { Chip(it.title, state.topic == it, strip) { state.choose(it) } }
        }
        if (state.signedIn && !state.websiteSignedIn && state.settings.current.offersWebsite)
            WebsiteOffer({ state.go(Page.Website()) }, { state.settings.update { it.copy(offersWebsite = false) } }, Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
        val topic = state.topic
        if (topic != null) EndlessList(state.listOf(topic), state)
        else if (LocalSkin.current?.kind == Skin.Kind.CINEMA) {
            val poster = page.list.entries.firstOrNull { it is VideoSummary && !it.isShort } as? VideoSummary
            EndlessList(page.list, state, insert = { if (state.shelf.isNotEmpty() && !state.settings.current.hideShorts) ShortsShelf(state.shelf, state) }, insertAt = 1, across = state.settings.current.pictureSize.ordinal + 1, without = poster?.key) {
                if (poster != null) item("poster") { Poster(poster, state) }
            }
        } else EndlessList(page.list, state, insertAt = 1, insert = { if (state.shelf.isNotEmpty() && !state.settings.current.hideShorts) ShortsShelf(state.shelf, state) })
    }
}

@Composable
fun SubscriptionsScreen(page: Page.Subscriptions, state: AppState) {
    LaunchedEffect(page) { state.loadOwnLists() }
    Column(Modifier.fillMaxSize()) {
        MainBar(state)
        EndlessList(page.list, state) {
            if (state.subscriptions.isNotEmpty()) item("channels") {
                LazyRow(contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)) {
                    items(state.subscriptions, key = { it.id }) {
                        Column(Modifier.width(72.dp).clip(RoundedCornerShape(8.dp)).clickable { state.openChannel(it.id, it.name) }.padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            ChannelPicture(it.avatarUrl, it.name, 56.dp)
                            Text(it.name, Modifier.padding(top = 6.dp, start = 4.dp, end = 4.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun YouScreen(page: Page.You, state: AppState) {
    LaunchedEffect(page) { state.loadOwnLists() }
    Column(Modifier.fillMaxSize()) {
        MainBar(state, "", settings = true)
        if (!state.signedIn) {
            DownloadsLink(state)
            Box(Modifier.weight(1f)) { SignInPrompt(state) }
            MadeBy(Modifier.padding(bottom = roomBelow()))
            return
        }
        LaunchedEffect(page.history) { state.start(page.history) }
        val muted = MaterialTheme.colorScheme.onSurfaceVariant
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp + roomBelow())) {
            item {
                Row(Modifier.fillMaxWidth().clickable { state.openOwnChannel() }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    ChannelPicture(state.owner?.pictureUrl, state.owner?.name.orEmpty(), 72.dp)
                    Column(Modifier.padding(start = 16.dp)) {
                        Text(state.owner?.name.orEmpty(), style = MaterialTheme.typography.headlineMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(listOfNotNull(state.owner?.handle, "View channel").joinToString(" • "), color = muted, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            item {
                Row(Modifier.padding(start = 16.dp, bottom = 8.dp)) { PillButton(if (state.incognito) "Turn off Incognito" else "Turn on Incognito", state::switchIncognito) { Icon(Icons.Outlined.VisibilityOff, null, Modifier.size(18.dp)) } }
            }
            item {
                Heading("History") { state.openFeed(Feed.HISTORY) }
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(state.videosIn(page.history.entries).take(20), key = { it.id }) {
                        Column(Modifier.width(150.dp).clickable { state.openVideo(it) }) {
                            Thumbnail(it, Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)))
                            Text(titleOf(it.id, it.title), Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(it.channel, color = muted, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
            item {
                Heading("Playlists", null)
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(state.playlists, key = { it.id }) {
                        Column(Modifier.width(150.dp).clickable { state.openPlaylist(it) }) {
                            PlaylistPicture(it, Modifier.fillMaxWidth())
                            Text(it.title, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
            item {
                Spacer(Modifier.height(16.dp))
                DownloadsLink(state)
                for (feed in listOf(Feed.WATCH_LATER, Feed.LIKED)) Text(feed.title, Modifier.fillMaxWidth().clickable { state.openFeed(feed) }.padding(16.dp), style = MaterialTheme.typography.bodyLarge)
                MadeBy()
            }
        }
    }
}

@Composable
private fun DownloadsLink(state: AppState) = Row(Modifier.fillMaxWidth().clickable { state.go(Page.Downloads) }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
    Icon(Icons.Outlined.Download, null, Modifier.size(24.dp))
    Text("Downloads", Modifier.padding(start = 16.dp), style = MaterialTheme.typography.bodyLarge)
}

@Composable
private fun Heading(text: String, viewAll: (() -> Unit)?) {
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
        if (viewAll != null) Text("View all", Modifier.clip(CircleShape).border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape).clickable(onClick = viewAll).padding(horizontal = 12.dp, vertical = 7.dp), style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
fun FeedScreen(page: Page.Feed, state: AppState) = Column(Modifier.fillMaxSize()) {
    BackBar(page.title, state)
    EndlessList(page.list, state, small = true)
}

@Composable
fun PlaylistScreen(page: Page.Playlist, state: AppState) = Column(Modifier.fillMaxSize()) {
    val about = page.list.details ?: page.summary
    val context = LocalContext.current
    val dark = isDark(state.settings.current)
    val tint = about.color?.let(::colorOf)?.let { if (dark) lerp(it, Color.Black, 0.35f) else lerp(it, Color.White, 0.6f) } ?: MaterialTheme.colorScheme.surfaceVariant
    fun play(shuffled: Boolean) {
        val videos = state.videosIn(page.list.entries).let { if (shuffled) it.shuffled() else it }
        videos.firstOrNull()?.let { state.openVideo(it, videos) }
    }
    Column(Modifier.background(tint)) { BackBar("", state) { IconButton({ state.searching = true }) { Icon(SearchIcon, "Search", Modifier.size(24.dp)) } } }
    EndlessList(page.list, state, small = true, onOpen = { state.openVideo(it, state.videosIn(page.list.entries)) }) {
        item("about") {
            val muted = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f)
            Column(Modifier.background(Brush.verticalGradient(listOf(tint, if (LocalSkin.current != null) tint.copy(alpha = 0f) else MaterialTheme.colorScheme.background))).padding(horizontal = 16.dp).padding(top = 16.dp, bottom = 8.dp)) {
                AsyncImage(about.thumbnailUrl, null, Modifier.fillMaxWidth().aspectRatio(16f / 9).clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.surfaceVariant), contentScale = ContentScale.Crop)
                Text(about.title, Modifier.padding(top = 16.dp), style = MaterialTheme.typography.headlineMedium)
                if (about.channel.isNotBlank()) Row(Modifier.padding(top = 5.dp).clickable { state.openChannel(about.channelId, about.channel) }, verticalAlignment = Alignment.CenterVertically) {
                    ChannelPicture(about.channelAvatarUrl, about.channel, 24.dp)
                    Text(about.channel, Modifier.padding(start = 8.dp), style = MaterialTheme.typography.bodySmall)
                }
                val facts = listOfNotNull("Playlist", about.videoCount?.let { "$it videos" }, about.views?.let { "%,d views".format(java.util.Locale.US, it) }).joinToString(" • ")
                Text(facts, Modifier.padding(top = 6.dp), color = muted, style = MaterialTheme.typography.bodySmall)
                Row(Modifier.padding(top = 12.dp), Arrangement.spacedBy(8.dp)) {
                    PillButton("Play all", { play(false) }, Modifier.weight(1f), strong = true, height = 40.dp) { Icon(Icons.Default.PlayArrow, null, Modifier.size(24.dp)) }
                    for ((icon, name, action) in listOf(Triple(Icons.Default.Shuffle, "Shuffle") { play(true) }, Triple(ShareIcon, "Share") { state.shareLink(context, "https://www.youtube.com/playlist?list=${about.id}") })) {
                        Box(Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.onBackground.copy(alpha = 0.1f)).clickable(onClick = action), Alignment.Center) { Icon(icon, name, Modifier.size(24.dp)) }
                    }
                }
            }
        }
    }
}

@Composable
fun ResultsScreen(page: Page.Search, state: AppState) = Column(Modifier.fillMaxSize()) {
    var filters by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton({ state.back() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", Modifier.glassCircle()) }
        Row(Modifier.weight(1f).padding(end = 12.dp).height(32.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant).clickable { state.searching = true }.padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(page.query, Modifier.weight(1f), fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (page.list.filters.isNotEmpty()) IconButton({ filters = true }, Modifier.size(48.dp, 32.dp)) { Icon(FilterIcon, "Filters", Modifier.size(24.dp)) }
        }
    }
    EndlessList(page.list, state)
    if (filters) Sheet({ filters = false }) {
        Text("Search filters", Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.headlineSmall)
        for (group in page.list.filters) {
            Text(group.title, Modifier.padding(start = 16.dp, top = 16.dp, bottom = 8.dp), style = MaterialTheme.typography.titleSmall)
            FlowRow(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) {
                for (filter in group.filters) if (filter.code != null || filter.chosen) Chip(filter.title, filter.chosen) {
                    filters = false
                    filter.code?.let { state.filter(page, it) }
                }
            }
        }
    }
}

/** Typing a search, with suggestions. */
@Composable
fun SearchScreen(state: AppState) {
    val start = (state.page as? Page.Search)?.query.orEmpty()
    var text by remember { mutableStateOf(TextFieldValue(start, TextRange(start.length))) }
    var suggestions by remember { mutableStateOf(emptyList<String>()) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    LaunchedEffect(text.text) {
        if (text.text.isBlank()) suggestions = emptyList() else {
            delay(150)
            suggestions = state.suggestions(text.text)
        }
    }
    Column(Modifier.fillMaxSize().pageBackground(MaterialTheme.colorScheme.background).clickable(remember { MutableInteractionSource() }, null) {}) {
        Row(Modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton({ state.searching = false }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", Modifier.glassCircle()) }
            Row(Modifier.weight(1f).padding(end = 12.dp).height(32.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant).padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) {
                    if (text.text.isEmpty()) Text("Search or paste a link", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    BasicTextField(
                        text, { text = it }, Modifier.fillMaxWidth().focusRequester(focus), singleLine = true, cursorBrush = SolidColor(MaterialTheme.colorScheme.onBackground),
                        textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onBackground),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { state.search(text.text) }),
                    )
                }
                if (text.text.isNotEmpty()) IconButton({ text = TextFieldValue() }) { Icon(Icons.Default.Close, "Clear", Modifier.size(18.dp)) }
            }
        }
        LazyColumn {
            items(suggestions) { words ->
                Row(Modifier.fillMaxWidth().clickable { state.search(words) }.padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(SearchIcon, null, Modifier.size(20.dp))
                    Text(words, Modifier.weight(1f).padding(start = 20.dp), style = MaterialTheme.typography.bodyLarge)
                    IconButton({ text = TextFieldValue("$words ", TextRange(words.length + 1)) }) { Icon(Icons.Outlined.NorthWest, "Edit", Modifier.size(18.dp)) }
                }
            }
        }
    }
}

@Composable
fun ChannelScreen(page: Page.ChannelPage, state: AppState) = Column(Modifier.fillMaxSize()) {
    val channel = page.channel
    BackBar(channel?.summary?.name ?: page.name, state) { IconButton({ state.searching = true }) { Icon(SearchIcon, "Search", Modifier.size(24.dp)) } }
    if (channel == null) {
        page.error?.let { Problem(it) { state.loadChannel(page) } } ?: Box(Modifier.fillMaxSize(), Alignment.Center) { Spinner() }
        return@Column
    }
    val list = page.lists[page.tab] ?: return@Column Message("This channel has nothing to show.")
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current
    var about by remember { mutableStateOf(false) }
    val row = remember { LazyListState() }
    EndlessList(list, state, small = true) {
        item("header") {
            Column(Modifier.padding(horizontal = 16.dp)) {
                channel.bannerUrl?.let { AsyncImage(it, null, Modifier.fillMaxWidth().aspectRatio(6.2f).clip(RoundedCornerShape(12.dp)), contentScale = ContentScale.Crop) }
                Row(Modifier.padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    ChannelPicture(channel.summary.avatarUrl, channel.summary.name, 72.dp)
                    Column(Modifier.padding(start = 16.dp)) {
                        ChannelName(channel.summary.name, if (channel.verified && channel.summary.mark == ChannelMark.NONE) ChannelMark.VERIFIED else channel.summary.mark, MaterialTheme.typography.headlineMedium, large = true)
                        channel.summary.handle?.let { Text(it, style = MaterialTheme.typography.labelMedium) }
                        Text(listOfNotNull(channel.summary.subscribers?.let { "${formatSubscribers(it)} subscribers" }, channel.videoCount?.let { "${formatSubscribers(it)} videos" }).joinToString(" • "), color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                    }
                }
                Row(Modifier.fillMaxWidth().padding(top = 12.dp).clickable { about = true }) {
                    val words = channel.summary.description.lineSequence().firstOrNull { it.isNotBlank() } ?: "More about this channel"
                    Text(words, Modifier.weight(1f, fill = false), color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Clip)
                    Text(" ...more", style = MaterialTheme.typography.labelMedium)
                }
                channel.link?.let { link ->
                    Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Link, null, Modifier.size(16.dp), tint = LINK)
                        Text(link.address, Modifier.weight(1f, fill = false).padding(start = 4.dp).clickable { state.openOutside(context, link.url) }, color = LINK, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        channel.moreLinks?.let { Text(" $it", Modifier.clickable { about = true }, style = MaterialTheme.typography.labelMedium) }
                    }
                }
                SubscribeButton(page.subscribed, { state.subscribe(page, it) }, Modifier.padding(top = 12.dp, bottom = 12.dp).fillMaxWidth(), height = 40.dp)
            }
        }
        stickyHeader("tabs") {
            Column(Modifier.coverBackground(colors.background)) {
                LazyRow(state = row, contentPadding = PaddingValues(horizontal = 4.dp)) {
                    items(page.lists.keys.sortedBy { channel.tabs.keys.indexOf(it) }) { tab ->
                        val chosen = tab == page.tab
                        Column(Modifier.width(IntrinsicSize.Max).clickable { page.tab = tab }.padding(horizontal = 12.dp)) {
                            Text(tab.title, Modifier.padding(top = 14.dp, bottom = 10.dp), color = if (chosen) colors.onBackground else colors.onSurfaceVariant, style = MaterialTheme.typography.titleMedium)
                            Box(Modifier.fillMaxWidth().height(2.dp).clip(CircleShape).background(if (chosen) colors.onBackground else Color.Transparent))
                        }
                    }
                }
                HorizontalDivider(color = colors.outlineVariant)
            }
        }
        val orders = list.filters.firstOrNull()?.filters.orEmpty()
        if (orders.isNotEmpty()) item("orders") {
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp), Arrangement.spacedBy(8.dp)) {
                for (order in orders) Chip(order.title, order.chosen) { order.code?.let { state.sort(page, it) } }
            }
        } else if (page.tab.hasOrders) item("orders") {
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp), Arrangement.spacedBy(8.dp)) {
                for (order in VideoOrder.entries) Chip(order.title, order == (page.orders[page.tab] ?: VideoOrder.LATEST)) { state.sort(page, order) }
            }
        } else item("gap") { Spacer(Modifier.height(8.dp)) }
    }
    if (about) Sheet({ about = false }) {
        var facts by remember { mutableStateOf<youthoob.core.ChannelAbout?>(null) }
        LaunchedEffect(Unit) { facts = state.aboutOf(channel) }
        Column(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(14.dp)) {
            Text(channel.summary.name, style = MaterialTheme.typography.headlineSmall)
            val text = (facts?.description ?: channel.summary.description).trim()
            if (text.isNotEmpty()) Text(text, style = MaterialTheme.typography.bodyMedium)
            val now = facts
            if (now == null) Spinner() else {
                for (link in now.links) Column(Modifier.fillMaxWidth().clickable { state.openOutside(context, link.url) }) {
                    Text(link.title, style = MaterialTheme.typography.bodyMedium)
                    Text(link.address, color = LINK, style = MaterialTheme.typography.bodyMedium)
                }
                Text("More info", style = MaterialTheme.typography.titleLarge)
                for (fact in listOfNotNull(now.address, now.country, now.joined, now.subscribers, now.videos, now.views)) Text(fact, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

private val LINK = Color(0xFF3EA6FF)

@Composable
fun SettingsScreen(state: AppState) = Column(Modifier.fillMaxSize()) {
    BackBar("Settings", state)
    val now = state.settings.current
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 32.dp + roomBelow())) {
        Part("Look") {
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp), Arrangement.spacedBy(6.dp)) {
                for (look in LookChoice.entries) {
                    val skin = skinOf(now.copy(look = look))
                    LookTile(look.title, now.look == look, Color(0xFF0F0F0F), skin?.ink ?: Color.White, colorOf(now.accent), skin, Modifier.width(112.dp)) { state.settings.update { it.copy(look = look) } }
                }
            }
            when (now.look) {
                LookChoice.YOUTUBE -> Unit
                LookChoice.GLASS -> {
                    LookOption(
                        "Glass effects", GlassEffects.entries, now.glassEffects, { it.title },
                        if (now.glassEffects == GlassEffects.FULL && !CAN_BLUR) "Real blur needs Android 12 or newer, so this phone shows Lite" else now.glassEffects.about,
                    ) { chosen -> state.settings.update { it.copy(glassEffects = chosen) } }
                    Option("Glow behind the video", "Lights up the page of a video in its colors. Only in the dark themes.", now.glassGlow) { on -> state.settings.update { it.copy(glassGlow = on) } }
                }
                LookChoice.AURORA -> LookOption("Moving lights", MovingLights.entries, now.movingLights, { it.title }, now.movingLights.about) { chosen -> state.settings.update { it.copy(movingLights = chosen) } }
                LookChoice.PAPER -> LookOption("Text size", TextSize.entries, now.textSize, { it.title }, "Changes every page") { chosen -> state.settings.update { it.copy(textSize = chosen) } }
                LookChoice.CINEMA -> LookOption("Picture size", PictureSize.entries, now.pictureSize, { it.title }, "How large the pictures are on Home") { chosen -> state.settings.update { it.copy(pictureSize = chosen) } }
            }
            if (!now.look.hasThemes) Text(
                "${now.look.title} is always ${if (now.look == LookChoice.PAPER) "bright" else "dark"}. The other looks keep the theme you chose for them.",
                Modifier.padding(horizontal = 16.dp, vertical = 6.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall,
            )
        }
        if (now.look.hasThemes) Part("Theme") {
            for (theme in ThemeChoice.entries) Choice(theme.title, now.theme == theme) { state.settings.update { it.copy(theme = theme) } }
        }
        Part("Color") {
            ColorPart(now) { change -> state.settings.update(change) }
        }
        Part("Playing") {
            Option("Autoplay the next video", null, now.autoplay) { on -> state.settings.update { it.copy(autoplay = on) } }
        }
        Part("Play videos in lists") {
            for (choice in PreviewChoice.entries) Choice(choice.title, now.previews == choice) { state.settings.update { it.copy(previews = choice) } }
        }
        Part("More") {
            Option("Keep playing outside the app", "Goes on while the screen is off or you use another app", now.playInBackground) { on -> state.settings.update { it.copy(playInBackground = on) } }
            if (now.playInBackground) Option("Play in background (sound only)", "The Home button keeps the sound playing without the small window. Pause it from your notifications.", now.soundOnlyOutside) { on ->
                state.settings.update { it.copy(soundOnlyOutside = on) }
            }
            Option("Skip sponsors", "Uses times that viewers sent to SponsorBlock, or finds sponsors by what is said", now.skipSponsors) { on -> state.settings.update { it.copy(skipSponsors = on) } }
            Option("Skip intros", "Opening titles that viewers marked in SponsorBlock", now.skipIntros) { on -> state.settings.update { it.copy(skipIntros = on) } }
            Option("Skip reminders", "Requests to like and subscribe that viewers marked in SponsorBlock", now.skipReminders) { on -> state.settings.update { it.copy(skipReminders = on) } }
            Option("Honest titles", "Titles that viewers wrote for DeArrow, in place of ones that promise too much", now.honestTitles) { on -> state.settings.update { it.copy(honestTitles = on) } }
            Option("Show dislikes", "Estimates by Return YouTube Dislike", now.showDislikes) { on -> state.settings.update { it.copy(showDislikes = on) } }
            Option("Hide Shorts", null, now.hideShorts) { on -> state.settings.update { it.copy(hideShorts = on) } }
        }
        val hidden = state.hiddenChannels.all
        if (hidden.isNotEmpty()) Part("Channels you hid") {
            var open by remember { mutableStateOf(false) }
            Row(Modifier.fillMaxWidth().clickable { open = !open }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(if (hidden.size == 1) "1 channel" else "${hidden.size} channels", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                Icon(if (open) Icons.Default.ExpandLess else Icons.Default.ExpandMore, if (open) "Close the list" else "Open the list")
            }
            if (open) for ((id, name) in hidden) Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                TextButton({ state.hiddenChannels.show(id) }) { Text("Show again") }
            }
        }
        Part("Account") {
            if (state.signedIn) {
                Option("Tell YouTube what you watch", "Lets your Home feed learn, and fills your history", now.reportWatching) { on -> state.settings.update { it.copy(reportWatching = on) } }
                if (!state.websiteSignedIn) Column(Modifier.fillMaxWidth().clickable { state.go(Page.Website()) }.padding(16.dp)) {
                    Text("Sign in to YouTube's website", style = MaterialTheme.typography.bodyLarge)
                    Text("For the same Home as on YouTube, writing comments, and new playlists", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                }
                Text("Sign out", Modifier.fillMaxWidth().clickable { state.signOut() }.padding(16.dp), style = MaterialTheme.typography.bodyLarge)
            } else Text("Sign in with Google", Modifier.fillMaxWidth().clickable { state.go(Page.SignIn) }.padding(16.dp), style = MaterialTheme.typography.bodyLarge)
        }
        Part("Version") {
            VersionRow(state)
        }
        MadeBy()
    }
}

/** A choice that only one of the looks has. */
@Composable
private fun <T> LookOption(title: String, options: List<T>, chosen: T, name: (T) -> String, about: String, onPick: (T) -> Unit) {
    Text(title, Modifier.padding(start = 16.dp, top = 14.dp, bottom = 8.dp), style = MaterialTheme.typography.titleSmall)
    Row(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp)) { for (option in options) Chip(name(option), option == chosen) { onPick(option) } }
    Text(about, Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 6.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
}

@Composable
private fun Part(text: String, content: @Composable ColumnScope.() -> Unit) = Column(if (LocalSkin.current != null) Modifier.padding(horizontal = 10.dp, vertical = 6.dp).fillMaxWidth().skinPanel().padding(bottom = 10.dp) else Modifier) {
    Text(text, Modifier.padding(start = 16.dp, top = 20.dp, bottom = 6.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.titleSmall)
    content()
}

@Composable
private fun Choice(text: String, chosen: Boolean, onClick: () -> Unit) = Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
    RadioButton(chosen, onClick)
    Text(text, style = MaterialTheme.typography.bodyLarge)
}

@Composable
private fun Option(text: String, about: String?, on: Boolean, onChange: (Boolean) -> Unit) = Row(Modifier.fillMaxWidth().clickable { onChange(!on) }.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
    Column(Modifier.weight(1f).padding(end = 12.dp)) {
        Text(text, style = MaterialTheme.typography.bodyLarge)
        if (about != null) Text(about, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
    }
    Switch(on, onChange)
}

@Composable
fun SignInScreen(state: AppState) = Column(Modifier.fillMaxSize()) {
    BackBar("Sign in", state)
    var attempt by remember { mutableIntStateOf(0) }
    // Stops asking Google as soon as the user leaves this screen.
    LaunchedEffect(attempt) { state.signIn() }
    val context = LocalContext.current
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    var inside by remember { mutableStateOf(false) }
    var byCode by remember { mutableStateOf(false) }
    val waiting = state.signInCode
    if (inside && waiting != null && state.signInError == null) {
        if (state.websiteSignedIn) Text("Now allow Youthoob+ on Google's page. Code: ${waiting.userCode}", Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.bodyMedium)
        Column(Modifier.padding(bottom = roomBelow())) { GooglePage(state, state.codePage(waiting), onSignedIn = state::websiteBegan) }
        return@Column
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp).padding(bottom = roomBelow()), Arrangement.spacedBy(16.dp), Alignment.CenterHorizontally) {
        val code = state.signInCode
        val error = state.signInError
        when {
            error != null -> Problem(error) { attempt++ }
            code == null -> CircularProgressIndicator(Modifier.padding(40.dp))
            !byCode -> {
                Text("Sign in on Google's page, then press Allow there. This is all you ever need.", style = MaterialTheme.typography.bodyLarge)
                PillButton("Sign in", { inside = true }, strong = true, height = 44.dp)
                TextButton({ byCode = true }) { Text("Sign in with a code instead") }
            }
            else -> {
                Text("Enter this code on Google's page:", style = MaterialTheme.typography.bodyLarge)
                Text(code.userCode, Modifier.clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant).padding(horizontal = 24.dp, vertical = 14.dp), fontSize = 28.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                PillButton("Copy code and open Google", {
                    state.copy(code.userCode)
                    state.openOutside(context, code.pageUrl)
                }, strong = true, height = 44.dp)
                Text("After you approve it there, come back here.", color = muted)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    Text("Waiting for you to approve it", Modifier.padding(start = 10.dp), color = muted)
                }
            }
        }
        for (note in listOf(
            "Your password stays on Google's page. This app never sees it.",
            "Google does not approve of other apps signing in this way and could restrict the account.",
            "While you are signed in, YouTube is told what you watch here. You can switch that off in Settings.",
            "Google's page will say you are signing in to YouTube on a TV.",
        )) Text(note, Modifier.fillMaxWidth(), color = muted, style = MaterialTheme.typography.bodySmall)
    }
}

/** For those who signed in before the app had YouTube's website, and for creating a channel. */
@Composable
fun WebsiteScreen(page: youthoob.android.Page.Website, state: AppState) = Column(Modifier.fillMaxSize().padding(bottom = roomBelow())) {
    BackBar(if (page.address == null) "Sign in to YouTube" else "YouTube", state)
    if (page.address != null) GooglePage(state, null, page.address) {}
    else GooglePage(state, null) {
        state.websiteBegan(it)
        state.websiteDone()
    }
}

/** Each look keeps the color that was picked for it. */
@Composable
private fun ColorPart(now: Settings, update: ((Settings) -> Settings) -> Unit) {
    val look = now.look
    androidx.compose.runtime.key(look) {
        ColorChoice(
            if (look == LookChoice.YOUTUBE) now.accent.takeIf { it != Settings().accent } else now.colors[look], LocalSkin.current?.ownAccent ?: colorOf(Settings().accent), AccentColors,
            Modifier.padding(horizontal = 16.dp, vertical = 8.dp), LocalSkin.current?.plain,
        ) { rgb ->
            update {
                if (look == LookChoice.YOUTUBE) it.copy(accent = rgb ?: Settings().accent) else it.copy(colors = if (rgb == null) it.colors - look else it.colors + (look to rgb))
            }
        }
    }
    if (look != LookChoice.YOUTUBE) Text("Only for ${look.title}. Every look keeps its own color.", Modifier.padding(horizontal = 16.dp, vertical = 4.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
}
