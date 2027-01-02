package youthoob.android

import youthoob.shared.TitleBook
import youthoob.shared.SleepTimer
import youthoob.core.HonestTitles
import youthoob.core.SkipKind
import youthoob.core.PlaylistChoice
import youthoob.shared.lineUp
import youthoob.shared.HiddenChannels
import androidx.compose.ui.platform.AndroidUiDispatcher
import androidx.compose.runtime.mutableStateMapOf
import android.net.ConnectivityManager
import youthoob.shared.AppUpdates
import youthoob.core.VideoOrder
import android.media.MediaScannerConnection
import android.os.Build
import android.os.Environment
import androidx.core.content.ContextCompat
import youthoob.core.PlayableStream
import youthoob.core.VideoDetails
import youthoob.core.VideoDownloader
import youthoob.core.VideoTrack
import youthoob.shared.Download
import youthoob.shared.Downloads
import youthoob.shared.Section
import youthoob.shared.clipFile
import youthoob.shared.clipSize
import youthoob.shared.clipSpeeds
import youthoob.android.player.ClipSaver
import youthoob.core.Channel
import youthoob.core.ChannelAbout
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import youthoob.android.player.PhonePlayer
import youthoob.core.AccountOwner
import youthoob.core.ChannelSummary
import youthoob.core.ChannelTab
import youthoob.core.Comment
import youthoob.core.CommentPage
import youthoob.core.Entry
import youthoob.core.Feed
import youthoob.core.HomeTopic
import youthoob.core.PlaylistSummary
import youthoob.core.Rating
import youthoob.core.SearchPage
import youthoob.core.Shelf
import youthoob.core.ChannelNeededException
import youthoob.core.RefusedException
import youthoob.core.isRefusal
import youthoob.core.SignInCode
import youthoob.core.SignInException
import youthoob.core.Transcript
import youthoob.core.VideoSummary
import youthoob.core.friendlyError
import youthoob.core.isConnectionLoss
import androidx.media3.common.PlaybackException
import android.net.NetworkCapabilities
import youthoob.shared.ChannelBook
import youthoob.shared.WatchTracker
import java.io.File
import java.io.IOException

/** Everything the screens show, and everything the user can do. */
class AppState(private val app: YouthoobApp) {
    private val scope = MainScope()
    private val sources = Sources(app)
    private val log = sources.log
    val settings = SettingsStore(app)
    val player = PhonePlayer(app, app.http)
    val book = ChannelBook(File(app.filesDir, "channels.json"), scope, sources.videos::cardDetails, { sources.videos.isRefused }, log)

    /** Android 11 and later let an app put videos where the Gallery finds them. Before that, they stay in the app's own folder. */
    private fun folder(kind: String) = if (Build.VERSION.SDK_INT >= 30) File(Environment.getExternalStoragePublicDirectory(kind), "Youthoob+") else File(app.getExternalFilesDir(kind) ?: app.filesDir, "Youthoob+")
    val downloads = Downloads(
        File(app.filesDir, "downloads.json"), folder(Environment.DIRECTORY_MOVIES), VideoDownloader(sources.loader), log,
        soundFolder = folder(Environment.DIRECTORY_MUSIC), workFolder = File(app.cacheDir, "downloads"),
        onSaved = {
            MediaScannerConnection.scanFile(app, arrayOf(it.absolutePath), null, null)
            say("Download finished")
        },
    )

    val updates = AppUpdates(BuildConfig.VERSION_NAME, ".apk", File(app.cacheDir, "updates"), log)

    init {
        scope.launch {
            // The first page goes before.
            delay(8_000)
            while (true) {
                updates.check()
                delay(AppUpdates.HALF_A_DAY_MS + 1000)
            }
        }
    }

    fun checkForUpdate() {
        scope.launch { updates.check(byUser = true) }
    }

    fun downloadUpdate() {
        scope.launch { updates.download() }
    }

    /** The video whose download quality is being chosen. */
    var choosingDownload by mutableStateOf<VideoSummary?>(null)

    fun download(video: VideoSummary, quality: Int) {
        choosingDownload = null
        val open = listOfNotNull(watch, short).firstOrNull { it.id == video.id }
        downloads.start(if (open == null) video else video.copy(title = open.title, channel = open.channel, channelId = open.channelId, durationSeconds = open.stream?.details?.durationSeconds ?: video.durationSeconds), quality)
        say("Downloading")
        ContextCompat.startForegroundService(app, Intent(app, DownloadService::class.java))
    }

    /** Qualities to offer for a download. Those of a video that is not open are not known yet. */
    fun downloadQualities(video: VideoSummary): List<Int> =
        listOfNotNull(watch, short).firstOrNull { it.id == video.id }?.stream?.details?.let(VideoDownloader::qualities)?.filter { it <= 1080 }?.ifEmpty { null } ?: listOf(1080, 720, 480, 360)

    /** Plays saved videos one after the other. Shorts play like any other video here, so that the next one follows. */
    fun playDownloads(list: List<Download>, first: Download) = openVideo(first.video.copy(isShort = false), list.map { it.video.copy(isShort = false) })

    /** Plays the file on this phone. The text around it still comes from YouTube when there is internet. */
    private fun savedStream(saved: Download): PlayableStream {
        val video = saved.video
        val details = VideoDetails(
            video.id, video.title, video.channel, video.durationSeconds, isLive = false,
            video = listOf(VideoTrack(saved.file.absolutePath, saved.quality, "", hasAudio = true)), audio = emptyList(), hlsUrl = null,
            channelId = video.channelId, loadPage = { sources.videos.load(video.id).loadPage() },
        )
        return PlayableStream.Direct(details, saved.quality, saved.file.absolutePath, audioUrl = null)
    }

    var signedIn by mutableStateOf(sources.account.signedIn)
        private set
    var owner by mutableStateOf<AccountOwner?>(null)
        private set

    // ---- Where the user is ----

    var tab by mutableStateOf(Tab.HOME)
        private set
    private val trails = Tab.entries.associateWith { mutableStateListOf(rootOf(it)) }
    private val trail get() = trails.getValue(tab)
    val page: Page get() = trail.last()
    /** What each tab shows first, and what is open in it now. Changing the tab leads to one of these. Pages that do something by themselves are left out. */
    val kept: List<Page> get() = trails.values.flatMap { listOf(it.first(), it.last()) }.distinct().filter { it !is Page.Shorts && it !is Page.Website && it != Page.SignIn }
    val atStart get() = tab == Tab.HOME && trail.size == 1

    /** The subject chosen above Home. Null for all. */
    var topic by mutableStateOf<HomeTopic?>(null)
        private set
    val topics = mutableStateListOf<HomeTopic>()
    val shelf = mutableStateListOf<VideoSummary>()

    private fun rootOf(tab: Tab): Page = when (tab) {
        Tab.HOME -> Page.Home(Listing { sources.feeds.load(Feed.HOME) })
        Tab.SHORTS -> Page.Shorts()
        Tab.SUBSCRIPTIONS -> Page.Subscriptions(Listing { sources.feeds.load(Feed.SUBSCRIPTIONS) })
        Tab.YOU -> Page.You(Listing { sources.feeds.load(Feed.HISTORY) })
    }

    /** Opens a tab. Touching the open one goes to its top, and then loads it again. */
    fun open(next: Tab) {
        if (next != tab) {
            if (next == Tab.SHORTS) closePlayer() else if (tab == Tab.SHORTS) player.clear()
            tab = next
            return
        }
        if (trail.size > 1) {
            trail.removeRange(1, trail.size)
            return
        }
        val list = when (val root = page) {
            is Page.Home -> root.list
            is Page.Subscriptions -> root.list
            else -> return
        }
        // An animation needs the screen's own clock, which the usual scope does not have. Without it the app crashes.
        if (list.scroll.firstVisibleItemIndex > 0) scope.launch(AndroidUiDispatcher.Main) { list.scroll.animateScrollToItem(0) } else refresh(list)
    }

    fun go(page: Page) {
        if (tab == Tab.SHORTS) player.engine.pause()
        trail.add(page)
        if (watch != null) makeSmall()
    }

    /** Returns false when there is nothing to go back to. */
    fun back(): Boolean {
        val open = watch
        when {
            fullscreen -> fullscreen = false
            expanded && open?.panel != null -> open.panel = null
            expanded && open != null -> makeSmall()
            trail.size > 1 -> trail.removeAt(trail.lastIndex)
            tab != Tab.HOME -> open(Tab.HOME)
            else -> return false
        }
        return true
    }

    // ---- Lists ----

    fun start(list: Listing) {
        if (list.started) return
        list.started = true
        more(list, list.first)
    }

    fun refresh(list: Listing) {
        if (list.loading) return
        sources.videos.askAgain()
        list.refreshing = list.entries.isNotEmpty()
        list.started = true
        more(list, list.first, again = true)
    }

    fun loadMore(list: Listing) {
        if (!list.loading && list.error == null) list.next?.let { more(list, it) }
    }

    fun retry(list: Listing) = more(list, list.next ?: list.first)

    private fun more(list: Listing, load: () -> SearchPage, again: Boolean = false) {
        list.loading = true
        list.error = null
        scope.launch {
            try {
                val suggested = list in suggestions()
                if (again && suggested) list.entries.mapTo(list.seen) { it.key }
                val found = withContext(Dispatchers.IO) { load().let { if (again && suggested) it.newFirst(list.seen) else it } }
                if (again && suggested) log("Loaded again: ${found.videos.count { it.id !in list.seen }} new of ${found.videos.size}")
                if (again) list.entries.clear()
                // Without this, the list would stay at its end, which was all it had until now.
                if (list.entries.isEmpty()) list.scroll.requestScrollToItem(list.place.first, list.place.second)
                val known = list.entries.mapTo(HashSet()) { it.key }
                val fresh: List<Entry> = found.entries.ifEmpty { found.channels + found.playlists + found.videos }
                list.entries += fresh.filter { known.add(it.key) && !(suggested && it is VideoSummary && hiddenChannels.has(book.complete(it))) }
                list.next = found.next
                list.notice = found.notice
                if (found.filters.isNotEmpty()) list.filters = found.filters
                found.playlist?.let { list.details = it }
                fresh.filterIsInstance<VideoSummary>().forEach { book.learn(it.channel, it.channelId, it.channelAvatarUrl, it.verified) }
                list.needsAccount = false
            } catch (e: CancellationException) {
                throw e
            } catch (e: SignInException) {
                signedIn = sources.account.signedIn
                list.needsAccount = !signedIn
                if (signedIn) list.error = friendlyError(e)
            } catch (e: Exception) {
                log("List failed: $e")
                list.error = friendlyError(e)
            } finally {
                list.loading = false
                list.refreshing = false
            }
        }
    }

    /** The lists that YouTube fills by itself. The others hold what the user asked for. */
    private fun suggestions() = trails.values.flatten().filterIsInstance<Page.Home>().map { it.list } + topicLists.values

    fun startHome() {
        val home = trails.getValue(Tab.HOME).first() as Page.Home
        if (home.list.started) return
        start(home.list)
        scope.launch {
            while (home.list.loading) delay(100)
            topics += withContext(Dispatchers.IO) { runCatching { sources.feeds.homeTopics() }.getOrDefault(emptyList()) }
            for (feed in listOf(Feed.MUSIC, Feed.GAMING, Feed.NEWS, Feed.SPORTS, Feed.LIVE, Feed.PODCASTS)) {
                if (topics.none { it.title == feed.title }) topics += HomeTopic(feed.title) { sources.feeds.load(feed) }
            }
            if (!settings.current.hideShorts) {
                shelf += withContext(Dispatchers.IO) { runCatching { sources.videos.shorts().videos }.getOrDefault(emptyList()) }.filter { it.title.isNotEmpty() }
            }
        }
        loadOwner()
    }

    private fun loadOwner() {
        if (signedIn) scope.launch { owner = withContext(Dispatchers.IO) { runCatching { sources.feeds.owner() }.getOrNull() } }
    }

    private val topicLists = HashMap<HomeTopic, Listing>()
    fun listOf(topic: HomeTopic) = topicLists.getOrPut(topic) { Listing(first = topic.load) }
    fun choose(topic: HomeTopic?) {
        this.topic = topic
    }

    fun openFeed(feed: Feed) = go(Page.Feed(feed.title, Listing { sources.feeds.load(feed) }))
    /** Searches again with one of YouTube's filters. */
    fun filter(page: Page.Search, code: String) {
        trail.removeAt(trail.lastIndex)
        trail.add(Page.Search(page.query, Listing { sources.videos.searchFiltered(page.query, code) }.also { it.filters = page.list.filters }))
    }

    /** Shows the open tab of a channel in another order. */
    fun sort(page: Page.ChannelPage, code: String) {
        val load = page.channel?.sorted ?: return
        val tab = page.tab
        page.lists[tab] = Listing(placeOf(page.lists[tab])) { load(tab, code) }.also { it.filters = page.lists[tab]?.filters.orEmpty() }
    }

    /** So that the page does not jump when its videos come in another order. */
    private fun placeOf(list: Listing?) = list?.scroll?.run { firstVisibleItemIndex to firstVisibleItemScrollOffset } ?: (0 to 0)

    /** Shows the videos or Shorts of a channel in another order. */
    fun sort(page: Page.ChannelPage, order: VideoOrder) {
        val tab = page.tab
        if ((page.orders[tab] ?: VideoOrder.LATEST) == order && page.lists[tab]?.error == null) return
        page.orders[tab] = order
        page.lists[tab] = Listing(placeOf(page.lists[tab])) { sources.videos.channelVideos(page.id, order, tab) }
    }

    fun openPlaylist(playlist: PlaylistSummary) = go(Page.Playlist(playlist, Listing { if (playlist.isOwn) sources.feeds.ownPlaylist(playlist.id) else sources.videos.playlist(playlist.id) }))

    // ---- The user's own lists ----

    val subscriptions = mutableStateListOf<ChannelSummary>()
    val playlists = mutableStateListOf<PlaylistSummary>()
    private var ownListsAsked = false

    fun loadOwnLists() {
        if (!signedIn || ownListsAsked) return
        ownListsAsked = true
        scope.launch {
            val channels = async(Dispatchers.IO) { runCatching { sources.feeds.subscribedChannels() }.onFailure { log("Channels failed: $it") }.getOrDefault(emptyList()) }
            val own = async(Dispatchers.IO) { runCatching { sources.feeds.playlists() }.onFailure { log("Playlists failed: $it") }.getOrDefault(emptyList()) }
            subscriptions += channels.await()
            playlists += own.await()
            if (subscriptions.isEmpty() && playlists.isEmpty()) ownListsAsked = false
        }
    }

    // ---- Search ----

    var searching by mutableStateOf(false)
    suspend fun suggestions(text: String): List<String> = withContext(Dispatchers.IO) { runCatching { sources.videos.suggestions(text) }.getOrDefault(emptyList()) }

    fun search(text: String) {
        val words = text.trim()
        searching = false
        if (words.isEmpty()) return
        val link = sources.videos.videoIdFromLink(words)
        if (link != null) openLink(words) else go(Page.Search(words, Listing { sources.videos.search(words) }))
    }

    /** Opens a link that was pasted, shared, or touched in another app. */
    fun openLink(text: String) {
        searching = false
        val link = Regex("https?://\\S+").find(text)?.value ?: return search(text)
        val playlist = Regex("[?&]list=((?:PL|OLAK|FL|UU)[\\w-]+)").find(link)?.groupValues?.get(1)
        val video = sources.videos.videoIdFromLink(link)
        val channel = Regex("youtube\\.com/channel/(UC[\\w-]+)").find(link)?.groupValues?.get(1)
        val handle = Regex("youtube\\.com/(@[^/?#]+)").find(link)?.groupValues?.get(1)
        when {
            video != null -> openVideo(VideoSummary(video, "", "", 0, isLive = false, isShort = false))
            playlist != null -> openPlaylist(PlaylistSummary(playlist, "Playlist"))
            channel != null -> openChannel(channel, "")
            handle != null -> openHandle(handle)
            else -> say("The app cannot open this link.")
        }
    }

    private fun openHandle(handle: String) {
        scope.launch {
            val id = withContext(Dispatchers.IO) { runCatching { sources.videos.channelIdOf(handle) }.getOrNull() }
            if (id != null) openChannel(id, handle) else say("This channel could not be found.")
        }
    }

    // ---- Channels ----

    fun openChannel(id: String?, name: String) {
        val known = id ?: book[name]?.channelId ?: return say("This channel could not be found.")
        val page = Page.ChannelPage(known, name)
        go(page)
        loadChannel(page)
    }

    fun openOwnChannel() {
        owner?.handle?.let(::openHandle)
    }

    /** What the channel says about itself. Null when it cannot be loaded. */
    suspend fun aboutOf(channel: Channel): ChannelAbout? = withContext(Dispatchers.IO) { runCatching { channel.about?.invoke() }.onFailure { log("About failed: $it") }.getOrNull() }

    fun loadChannel(page: Page.ChannelPage) {
        page.error = null
        scope.launch {
            try {
                val channel = withContext(Dispatchers.IO) { sources.videos.channel(page.id) }
                channel.tabs.forEach { (tab, load) -> page.lists[tab] = Listing(first = load) }
                page.tab = channel.tabs.keys.firstOrNull() ?: ChannelTab.VIDEOS
                page.channel = channel
                if (signedIn) page.subscribed = withContext(Dispatchers.IO) { runCatching { sources.actions.isSubscribed(page.id) }.getOrNull() }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log("Channel failed: $e")
                page.error = friendlyError(e)
            }
        }
    }

    fun subscribe(page: Page.ChannelPage, on: Boolean) {
        val before = page.subscribed
        page.subscribed = on
        edit(if (on) "Subscribed" else "Unsubscribed", { page.subscribed = before }) { sources.actions.setSubscribed(page.id, on) }
    }

    // ---- The open video ----

    var watch by mutableStateOf<Watch?>(null)
        private set
    /** False while the video plays in the small window. */
    var expanded by mutableStateOf(false)
    var fullscreen by mutableStateOf(false)
    var inPictureInPicture by mutableStateOf(false)
    private var playJob: Job? = null
    private var askedAt = 0L
    private val passed = ArrayDeque<VideoSummary>()

    /** Sends the reports about what was watched, one after the other. */
    private val reports = CoroutineScope(Dispatchers.IO.limitedParallelism(1))

    init {
        player.onEnded = ::ended
        player.bands = settings.current.bands
        player.onStarted = { log("Playing after ${(System.nanoTime() - askedAt) / 1_000_000} ms") }
        player.onFailed = { error ->
            log("Player failed: ${error.errorCodeName}")
            val lost = error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED || error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT
            (short ?: watch)?.let { recover(it, lost) }
        }
        player.onStruggling = ::playEasier
    }

    private val maxQuality get() = settings.current.quality.takeIf { it > 0 }
        ?: minOf(app.resources.displayMetrics.run { minOf(widthPixels, heightPixels) }.coerceIn(480, 1080), player.keeper.best)

    /** Goes on in a lower quality, unless the user has picked one. */
    private fun playEasier(reason: String) {
        val target = short ?: watch ?: return
        val stream = target.stream ?: return
        log("Playing ${stream.quality}p${stream.fps} badly: $reason")
        if (settings.current.quality > 0 || stream !is PlayableStream.Direct || downloads.saved(target.id) != null) return
        val lower = player.keeper.lower(stream.quality, stream.details.video.map { it.quality }) ?: return
        scope.launch {
            withContext(Dispatchers.IO) { runCatching { sources.resolver.select(stream.details, lower) } }.onSuccess {
                if ((short ?: watch) !== target || target.stream !== stream) return@onSuccess
                target.stream = it
                player.play(it, target.video, player.engine.currentPosition)
                say("${it.quality}p for now, so that it plays smoothly")
            }.onFailure { log("No easier quality: $it") }
        }
    }

    fun openVideo(video: VideoSummary, queue: List<VideoSummary> = emptyList()) {
        if (video.isShort && queue.isEmpty()) return openShort(video)
        if (tab == Tab.SHORTS && page is Page.Shorts) tab = Tab.HOME
        val open = watch
        if (open != null && open.id == video.id && open.error == null) {
            expanded = true
            return
        }
        open?.let { passed.addLast(it.video) }
        // A video that already plays in the list goes on from there, and its links are known.
        val shown = preview?.takeIf { it.video.id == video.id }?.stream
        val from = if (shown != null) previewer.engine.currentPosition else 0
        endPreview()
        begin(Watch(video, queue), shown?.details, from)
        expanded = true
    }

    /** Lines [video] up as the last one, or right after the one that is playing. Opens it when nothing is. */
    fun addToQueue(video: VideoSummary, next: Boolean) {
        val now = watch ?: return openVideo(video, listOf(video)).also { watch?.goesOn = true }
        if (now.queue.isEmpty()) now.goesOn = true
        now.queue = now.queue.ifEmpty { listOf(now.video) }.lineUp(video, now.id, next)
        say(if (next) "Plays next" else "Added to the queue")
    }

    /** The video whose playlists are being chosen. */
    var saving by mutableStateOf<SaveChoice?>(null)

    fun chooseSaving(videoId: String) {
        if (!signedIn) return go(Page.SignIn)
        val choice = SaveChoice(videoId)
        saving = choice
        scope.launch {
            withContext(Dispatchers.IO) { runCatching { sources.actions.playlistsFor(videoId) } }
                .onSuccess { choice.playlists = it }.onFailure { log("Playlists failed: $it"); choice.error = friendlyError(it) }
        }
    }

    fun setInPlaylist(choice: SaveChoice, playlist: PlaylistChoice, on: Boolean) {
        fun show(value: Boolean) {
            choice.playlists = choice.playlists?.map { if (it.id == playlist.id) it.copy(contains = value) else it }
        }
        show(on)
        edit(if (on) "Saved to ${playlist.title}" else "Removed from ${playlist.title}", { show(!on) }) { sources.actions.setInPlaylist(choice.videoId, playlist.id, on) }
    }

    val sleep = SleepTimer()
    val titles = TitleBook(scope, log) { HonestTitles().of(it) }

    /** While this is on, nothing that is watched goes into the history of the account. It ends with the app. */
    var incognito by mutableStateOf(false)
        private set

    fun switchIncognito() {
        incognito = !incognito
        if (!incognito) say("Incognito is off")
    }

    val hiddenChannels = HiddenChannels(File(app.filesDir, "hidden channels.json"))

    /** Takes everything of the video's channel out of the suggestions, and tells YouTube where it lets us. */
    fun hideChannel(video: VideoSummary) {
        hiddenChannels.hide(video)
        suggestions().forEach { list -> list.entries.removeAll { it is VideoSummary && hiddenChannels.has(book.complete(it)) } }
        shelf.removeAll { hiddenChannels.has(book.complete(it)) }
        say("${video.channel} will not be suggested anymore. You can undo this in Settings.")
        val key = video.hideChannelKey ?: return
        scope.launch(Dispatchers.IO) { runCatching { sources.actions.notInterested(key) }.onFailure { log("Hiding a channel on YouTube failed: $it") } }
    }

    fun openComments(video: VideoSummary) {
        openVideo(video)
        watch?.panel = Panel.COMMENTS
    }

    private fun begin(next: Watch, known: VideoDetails? = null, from: Long = 0) {
        watch = next
        player.clear()
        play(next, from, known)
        scope.launch { loadAround(next) }
    }

    private fun isOnline(): Boolean {
        val networks = app.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        return networks.getNetworkCapabilities(networks.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
    }

    private fun isOpen(target: Watch) = watch === target || short === target

    /** With [goesOn], the video was playing before and lost its connection. */
    private fun play(target: Watch, from: Long = 0, known: VideoDetails? = null, goesOn: Boolean = false) {
        playJob?.cancel()
        askedAt = System.nanoTime()
        target.error = null
        target.refused = false
        target.official = false
        target.offline = goesOn
        playJob = scope.launch {
            if (goesOn) delay(1_000)
            var tries = 0
            while (true) try {
                if (goesOn || tries > 0) while (!isOnline()) delay(500)
                downloads.saved(target.id)?.let { saved ->
                    val stream = savedStream(saved)
                    target.details = stream.details
                    target.stream = stream
                    player.play(stream, target.video, from)
                    target.offline = false
                    launch { follow(target) }
                    return@launch
                }
                val details = (if (tries == 0) known ?: target.ahead?.await() else null) ?: withContext(Dispatchers.IO) { sources.loader.load(target.id) }
                target.details = details
                val stream = withContext(Dispatchers.IO) { sources.resolver.begin(details, maxQuality) }
                target.stream = stream
                log("Sound: ${stream.details.language ?: "one language"}, ${stream.details.languages.size} to choose from${if (details.usedBackup) ", backup" else ""}${if (stream is PlayableStream.Hls) ", HLS" else ""}")
                // Whoever paused the video while it waited does not want it to start.
                val paused = goesOn && !player.engine.playWhenReady
                player.play(stream, target.video, if (stream.details.isLive) androidx.media3.common.C.TIME_UNSET else from)
                if (paused) player.engine.pause()
                target.offline = false
                if (stream.details.subtitles.isNotEmpty() && settings.current.subtitles) loadSubtitles(target)
                launch { follow(target) }
                val confirmed = withContext(Dispatchers.IO) { runCatching { sources.resolver.confirm(stream, maxQuality) }.getOrDefault(stream) }
                if (confirmed !== stream) {
                    target.details = confirmed.details
                    target.stream = confirmed
                    val resting = !player.engine.playWhenReady
                    player.play(confirmed, target.video, player.engine.currentPosition)
                    if (resting) player.engine.pause()
                }
                return@launch
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log("Video failed: $e")
                if (isConnectionLoss(e) || !isOnline()) {
                    target.offline = true
                    delay(minOf(1_000L * ++tries, 8_000L))
                    continue
                }
                target.offline = false
                target.refused = e is RefusedException || isRefusal(e.message)
                if (target.refused && sources.website.signedIn && !target.video.isShort) useOfficial(target) else target.error = friendlyError(e)
                return@launch
            }
        }
    }

    private companion object {
        /** As sharp as a card on a phone can show, without using much data. */
        const val PREVIEW_QUALITY = 480
        const val CLIP_QUALITY = 1080
        /** YouTube's links work for some hours. */
        const val LINKS_LAST = 3_600_000_000_000
    }

    /** YouTube's own page plays what it refuses to unknown visitors. */
    private fun useOfficial(target: Watch) {
        player.clear()
        target.official = true
    }

    private var recovered: Watch? = null

    /** Links end after some hours, and connections break. New links go on from the same place, but only once in a row. */
    private fun recover(target: Watch, lost: Boolean) {
        target.ahead = null
        // Without a connection it just waits, however long that takes.
        if (lost && downloads.saved(target.id) == null) return play(target, player.engine.currentPosition, goesOn = true)
        if (recovered === target) {
            target.error = "This video stopped. Try again."
            return
        }
        recovered = target
        play(target, player.engine.currentPosition)
    }

    fun tryAgain() {
        sources.videos.askAgain()
        recovered = null
        watch?.let { play(it, player.engine.currentPosition) }
    }

    /** Skips sponsors, and tells YouTube what is watched when the user is signed in and allows it. */
    private suspend fun follow(target: Watch) {
        val tracker = WatchTracker(target.id, sources.reporter, reports, log)
        try {
            var seconds = 0
            var before = 0.0
            // What was opened incognito stays out of the history, also when incognito ends before the video does.
            var hidden = false
            while (scope.isActive) {
                delay(250)
                player.refresh()
                val now = player.position / 1000.0
                target.section?.let { if (it.isOver(before, now, player.duration / 1000.0)) player.seekTo((it.from * 1000).toLong()) }
                before = now
                val skips = settings.current.skips
                target.skips.firstOrNull { it.kind in skips && now >= it.from && now < it.to - 0.5 && it !in target.skipped }?.let {
                    target.skipped += it
                    player.seekTo((it.to * 1000).toLong())
                    target.lastSkip = it
                    scope.launch {
                        delay(6_000)
                        if (target.lastSkip === it) target.lastSkip = null
                    }
                }
                if (++seconds % 4 != 0) continue
                if (incognito) hidden = true
                if (sleep.isOver() && player.playing) {
                    player.toggle()
                    say("Sleep timer: the video is paused")
                }
                if (now > 30) recovered = null
                if (signedIn && settings.current.reportWatching && !hidden) tracker.update(now, player.speed.toDouble(), player.playing && !player.waiting) else tracker.stop()
            }
        } finally {
            tracker.finish()
        }
    }

    private suspend fun loadPage(target: Watch, details: VideoDetails) {
        target.page = withContext(Dispatchers.IO) { runCatching { details.loadPage() }.onFailure { log("Page failed: $it") }.getOrNull() } ?: youthoob.core.VideoPage()
        target.page?.let { book.learn(target.channel, target.channelId, it.channelAvatarUrl) }
    }

    private suspend fun loadDislikes(target: Watch) {
        if (settings.current.showDislikes) target.dislikes = withContext(Dispatchers.IO) { runCatching { sources.dislikes.dislikes(target.id) }.getOrNull() }
    }

    private suspend fun loadAround(target: Watch) {
        while (target.stream == null && target.error == null && isOpen(target)) delay(50)
        val stream = target.stream ?: return
        if (target.page == null) scope.launch { loadPage(target, stream.details) }
        if (target.dislikes == null) scope.launch { loadDislikes(target) }
        loadAccount(target)
        if (target.commentsState == Loading.NOT_YET) loadComments(target)
    }

    /** What depends on the user: sponsors to skip, and what the account thinks of the video. */
    private fun loadAccount(target: Watch) {
        if (settings.current.skips.isNotEmpty()) scope.launch { loadSkips(target) }
        if (signedIn) scope.launch {
            target.rating = withContext(Dispatchers.IO) { runCatching { sources.actions.ratingOf(target.id) }.getOrDefault(Rating.NONE) }
            target.channelId?.let { id -> target.subscribed = withContext(Dispatchers.IO) { runCatching { sources.actions.isSubscribed(id) }.getOrNull() } }
        }
    }

    private fun ended() {
        // A Short starts over until the user moves on.
        if (short != null) return if (sleep.endsHere()) Unit else player.replay()
        val now = watch ?: return
        if (sleep.endsHere() || !settings.current.autoplay || now.video.isShort) return
        next()
    }

    val upNext: VideoSummary? get() {
        val now = watch ?: return null
        val place = now.queue.indexOfFirst { it.id == now.id }
        now.queue.getOrNull(place + 1)?.let { return it }
        return if (now.queue.isNotEmpty() && !now.goesOn) null else now.page?.related?.firstOrNull { !it.isShort && !it.isLive && !hiddenChannels.has(book.complete(it)) && passed.none { old -> old.id == it.id } }
    }

    /** Plays on in the small window. A video that failed has nothing to show there. */
    fun makeSmall() = if (watch?.error != null) closePlayer() else expanded = false

    fun next() {
        val now = watch ?: return
        upNext?.let {
            passed.addLast(now.video)
            val inQueue = now.queue.any { video -> video.id == it.id }
            begin(Watch(it, if (inQueue) now.queue else emptyList()).also { next -> next.goesOn = inQueue && now.goesOn })
        }
    }

    fun previous() {
        if (player.position > 5_000 || passed.isEmpty()) return player.seekTo(0)
        val last = passed.removeLast()
        val queue = watch?.queue.orEmpty().takeIf { list -> list.any { it.id == last.id } }.orEmpty()
        begin(Watch(last, queue).also { it.goesOn = queue.isNotEmpty() && watch?.goesOn == true })
    }

    fun closePlayer() {
        playJob?.cancel()
        watch = null
        expanded = false
        fullscreen = false
        passed.clear()
        player.clear()
    }

    fun changeQuality(quality: Int) {
        settings.update { it.copy(quality = quality) }
        val target = watch ?: return
        if (downloads.saved(target.id) != null) return
        val details = target.stream?.details ?: return
        scope.launch {
            val changed = withContext(Dispatchers.IO) { runCatching { sources.resolver.select(details, maxQuality) } }
            changed.onSuccess {
                if (watch !== target) return@onSuccess
                target.stream = it
                player.play(it, target.video, player.engine.currentPosition)
            }.onFailure { say(friendlyError(it)) }
        }
    }

    /** Changes to another of the languages that the video has, for this video only. */
    fun changeLanguage(title: String) {
        val target = watch ?: return
        val details = target.stream?.details ?: return
        scope.launch {
            withContext(Dispatchers.IO) { runCatching { sources.resolver.select(details.copy(spoken = title), maxQuality) } }.onSuccess {
                if (watch !== target) return@onSuccess
                target.stream = it
                player.play(it, target.video, player.engine.currentPosition)
            }.onFailure { say(friendlyError(it)) }
        }
    }

    /** Starts choosing a part of the video, from the moment that is playing. */
    fun chooseSection(target: Watch) {
        fullscreen = false
        target.panel = null
        val duration = player.duration / 1000.0
        if (target.stream?.details?.isLive != false || duration < 2) return say("This video cannot be cut.")
        target.section = Section.around(player.position / 1000.0, duration)
    }

    /** Made when it is first needed, so that the app opens as fast as before. */
    private val clips by lazy { ClipSaver(app, app.http) }
    /** How much of a clip is saved, or null when none is on its way. */
    var clipProgress by mutableStateOf<Float?>(null)
        private set

    /** Whether clips keep all pictures of videos that have more than usual. */
    private var allPictures by mutableStateOf(true)

    /** Pictures a second of the open video. A downloaded one does not say, but the player finds out. */
    fun clipFps(target: Watch) = target.stream?.fps?.takeIf { it > 0 } ?: player.engine.videoFormat?.frameRate?.takeIf { it > 0 }?.roundToInt() ?: 0
    fun clipQuality(target: Watch) = minOf(target.stream?.quality ?: 0, CLIP_QUALITY)
    fun chosenFps(target: Watch) = clipSpeeds(clipFps(target)).let { if (allPictures) it.first() else it.last() }
    fun chooseFps(target: Watch, fps: Int) {
        allPictures = fps == clipFps(target)
    }

    fun saveClip(target: Watch) {
        val section = target.section ?: return
        val open = target.stream ?: return
        if (clipProgress != null) return
        if (section.to - section.from > Section.LONGEST_CLIP) return say("A clip can be up to 5 minutes long.")
        val fps = chosenFps(target).takeIf { it != clipFps(target) }
        val expected = clipSize(clipQuality(target), chosenFps(target), section.to - section.from)
        clipProgress = 0f
        ContextCompat.startForegroundService(app, Intent(app, DownloadService::class.java))
        scope.launch {
            try {
                // Sharper clips are too big to send, and take a phone too long.
                val stream = if (open.quality <= CLIP_QUALITY) open else withContext(Dispatchers.IO) { sources.resolver.select(open.details, CLIP_QUALITY) }
                val sound = stream.quality == 0
                val type = if (sound) "m4a" else "mp4"
                val file = withContext(Dispatchers.IO) { clipFile(File(folder(if (sound) Environment.DIRECTORY_MUSIC else Environment.DIRECTORY_MOVIES), "Clips"), target.title, section.from, type) }
                val began = System.nanoTime()
                clips.save(stream, section, fps, File(app.cacheDir, "clips/clip.$type"), file) { clipProgress = it }
                log("Clip of ${(section.to - section.from).toInt()} s in ${stream.quality}p saved in ${(System.nanoTime() - began) / 1_000_000} ms, ${file.length() / 1000} KB, expected ${expected / 1000}, fps ${fps ?: "all"}")
                MediaScannerConnection.scanFile(app, arrayOf(file.absolutePath), null, null)
                say("Clip saved in ${if (sound) "Music" else "Movies"}/Youthoob+/Clips")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log("Clip failed: $e, ${e.cause}")
                say("The clip could not be saved.")
            } finally {
                clipProgress = null
            }
        }
    }

    fun changeBands(bands: List<Int>) {
        settings.update { it.copy(bands = bands) }
        player.bands = bands
    }

    fun switchSubtitles(on: Boolean) {
        settings.update { it.copy(subtitles = on) }
        if (on) watch?.let(::loadSubtitles)
    }

    /** The times that viewers marked, or else what the app finds by listening. That waits until the video plays, so that it cannot slow down the start. */
    private suspend fun loadSkips(target: Watch) {
        target.skips = withContext(Dispatchers.IO) { runCatching { sources.sponsors.parts(target.id, settings.current.skips) } }.onFailure { log("Sponsor times failed: $it") }.getOrDefault(emptyList())
        if (!settings.current.skipSponsors || target.skips.any { it.kind == SkipKind.SPONSOR }) return
        while (watch === target && (target.page == null || !player.hasPicture)) delay(200)
        val details = target.details ?: return
        if (watch !== target) return
        target.skips += withContext(Dispatchers.IO) { runCatching { youthoob.core.SponsorFinder.listen(sources.videos, details, target.page?.description.orEmpty()) } }
            .onSuccess { log("Sponsors found by listening: ${it.joinToString { part -> "${part.from.toInt()}-${part.to.toInt()}" }.ifEmpty { "none" }}") }
            .onFailure { log("Listening for sponsors failed: $it") }.getOrDefault(emptyList())
    }

    private fun loadSubtitles(target: Watch) {
        if (target.transcript != null) return
        val details = target.stream?.details
        if (details == null || details.subtitles.isEmpty()) return say("This video has no subtitles.")
        scope.launch { target.transcript = transcriptOf(details) }
    }

    /** The English subtitles, or the first ones. Null when there are none or they cannot be loaded. */
    private suspend fun transcriptOf(details: VideoDetails): Transcript? {
        val all = details.subtitles
        val chosen = all.firstOrNull { it.language.startsWith("en") && !it.automatic } ?: all.firstOrNull { it.language.startsWith("en") } ?: all.firstOrNull() ?: return null
        return withContext(Dispatchers.IO) { runCatching { Transcript.parse(sources.videos.subtitleText(chosen)) } }.onFailure { log("Subtitles failed: $it") }.getOrNull()
    }

    fun loadComments(target: Watch, more: Boolean = false) {
        if (target.commentsState == Loading.NOW || more && target.moreComments == null) return
        target.commentsState = Loading.NOW
        target.commentsJob = scope.launch {
            try {
                val load = target.moreComments?.takeIf { more } ?: { sources.videos.comments(target.id, target.newestComments) }
                val found = withContext(Dispatchers.IO) { load() }
                if (!more) target.comments.clear()
                val known = target.comments.mapTo(HashSet()) { it.id }
                target.comments += found.comments.filter { known.add(it.id) }
                target.moreComments = found.next
                found.total?.let { target.commentCount = it }
                target.commentsState = if (found.disabled) Loading.OFF else Loading.DONE
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log("Comments failed: $e")
                target.commentsState = Loading.FAILED
            }
        }
    }

    /** Loads the comments again in the other order. */
    fun sortComments(target: Watch, newestFirst: Boolean) {
        if (target.newestComments == newestFirst) return
        target.commentsJob?.cancel()
        target.commentsState = Loading.NOT_YET
        target.newestComments = newestFirst
        target.comments.clear()
        target.moreComments = null
        loadComments(target)
    }

    /** Null when they could not be loaded. */
    suspend fun repliesOf(load: () -> CommentPage): CommentPage? = withContext(Dispatchers.IO) { runCatching { load() }.onFailure { log("Replies failed: $it") }.getOrNull() }

    // ---- Videos that play by themselves in a list ----

    var preview by mutableStateOf<Preview?>(null)
        private set
    var previewSound by mutableStateOf(false)
        private set
    var previewCaptions by mutableStateOf(true)
        private set
    private var previewJob: Job? = null
    /** Those that ended or failed. They do not start again by themselves. */
    private val previewed = HashSet<String>()

    /** A player of its own, so that a preview never disturbs the open video. */
    val previewer by lazy {
        PhonePlayer(app, app.http, preview = true).also {
            it.onEnded = ::previewOver
            it.onFailed = { error ->
                log("Preview failed: ${error.errorCodeName}")
                previewOver()
            }
        }
    }

    private fun previewOver() {
        preview?.let { previewed += it.video.id }
        endPreview()
    }

    fun canPreview(video: VideoSummary) = !video.isShort && video.id !in previewed

    /** Asks again each time, because the phone may have left the Wi-Fi. Previews rest while YouTube refuses videos. */
    fun previewsNow() = !sources.videos.isRefused && when (settings.current.previews) {
        PreviewChoice.ALWAYS -> true
        PreviewChoice.WIFI -> !(app.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager).isActiveNetworkMetered
        PreviewChoice.OFF -> false
    }

    fun startPreview(video: VideoSummary) {
        endPreview()
        val next = Preview(video)
        preview = next
        val asked = System.nanoTime()
        previewer.onStarted = { log("Preview after ${(System.nanoTime() - asked) / 1_000_000} ms") }
        previewer.hear(previewSound)
        previewJob = scope.launch {
            try {
                val stream = withContext(Dispatchers.IO) { sources.resolver.start(video.id, PREVIEW_QUALITY) }
                next.stream = stream
                previewer.play(stream, video)
                launch { loadCaptions(next) }
                val confirmed = withContext(Dispatchers.IO) { runCatching { sources.resolver.confirm(stream, PREVIEW_QUALITY) }.getOrDefault(stream) }
                if (confirmed !== stream) {
                    next.stream = confirmed
                    previewer.play(confirmed, video, previewer.engine.currentPosition)
                }
                while (true) {
                    delay(250)
                    previewer.refresh()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log("Preview failed: $e")
                previewOver()
            }
        }
    }

    fun endPreview() {
        if (preview == null) return
        previewJob?.cancel()
        preview = null
        previewer.clear()
    }

    private suspend fun loadCaptions(target: Preview) {
        if (previewCaptions && target.transcript == null) target.stream?.details?.let { target.transcript = transcriptOf(it) }
    }

    fun switchPreviewSound() {
        previewSound = !previewSound
        previewer.hear(previewSound)
    }

    fun switchPreviewCaptions() {
        previewCaptions = !previewCaptions
        preview?.let { scope.launch { loadCaptions(it) } }
    }

    // ---- Shorts ----

    fun openShort(first: VideoSummary, others: List<VideoSummary> = emptyList()) {
        closePlayer()
        val page = Page.Shorts()
        page.videos += listOf(first) + others.dropWhile { it.id != first.id }.drop(1).filter { it.isShort }
        go(page)
    }

    fun startShorts(page: Page.Shorts) {
        if (page.videos.size - page.index > 4 || page.loading || page.asked && page.next == null) return
        page.loading = true
        page.error = null
        scope.launch {
            try {
                val load = page.next ?: { sources.videos.shorts() }
                val found = withContext(Dispatchers.IO) { load() }
                val known = page.videos.mapTo(HashSet()) { it.id }
                page.videos += found.videos.filter { known.add(it.id) }
                page.next = found.next
                page.asked = true
                scope.launch {
                    book.find(found.videos)
                    skipHidden(page)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log("Shorts failed: $e")
                page.error = friendlyError(e)
            } finally {
                page.loading = false
            }
        }
    }

    /** Takes the Shorts of hidden channels out of those that are still to come. */
    private fun skipHidden(page: Page.Shorts) {
        val now = page.index
        val gone = page.videos.filterIndexed { place, video -> place > now && hiddenChannels.has(book.complete(video)) }.toSet()
        if (gone.isNotEmpty()) page.videos.removeAll(gone)
        startShorts(page)
    }

    /** Hides the channel of the Short on screen. The next one, of another channel, then takes its place. */
    fun hideShortChannel(watch: Watch) {
        val page = page as? Page.Shorts ?: return
        hideChannel(watch.video.copy(channel = watch.channel, channelId = watch.channelId))
        skipHidden(page)
        if (page.videos.getOrNull(page.index)?.id == watch.id && page.videos.size > page.index + 1) page.turnTo = page.index + 1
    }

    var short by mutableStateOf<Watch?>(null)
        private set

    fun showShort(page: Page.Shorts, index: Int) {
        page.index = index
        val video = page.videos.getOrNull(index) ?: return
        val open = short
        if (open?.id == video.id && open.error == null && player.engine.mediaItemCount > 0) return player.engine.play()
        val next = shorts[video.id]?.takeIf { it.error == null && System.nanoTime() - it.since < LINKS_LAST } ?: Watch(video)
        remember(next)
        short = next
        player.clear()
        play(next, known = next.details)
        if (!next.surrounded) scope.launch { loadNumbers(next) }
        startShorts(page)
        preparing?.cancel()
        preparing = scope.launch { prepareNext(page, index + 1, next) }
    }

    /** The Shorts around the one on screen, so that going to the next or back shows everything at once. */
    private val shorts = LinkedHashMap<String, Watch>()
    private var preparing: Job? = null

    private fun remember(watch: Watch) {
        shorts.remove(watch.id)
        shorts[watch.id] = watch
        while (shorts.size > 6) shorts.remove(shorts.keys.first())
    }

    /** The numbers on a Short are what one looks at first, so nothing here waits for the video to play. */
    private suspend fun loadNumbers(target: Watch, visible: Boolean = true) {
        target.surrounded = visible
        if (target.dislikes == null) scope.launch { loadDislikes(target) }
        if (target.commentsState == Loading.NOT_YET || target.commentsState == Loading.FAILED) loadComments(target)
        while (target.details == null && target.error == null && (!visible || isOpen(target))) delay(30)
        val details = target.details ?: return
        if (target.page == null && !target.pageAsked) {
            target.pageAsked = true
            scope.launch { loadPage(target, details) }
        }
        if (visible) loadAccount(target)
    }

    /** Finds the links and numbers of the Short that comes next, as soon as this one plays. */
    private suspend fun prepareNext(page: Page.Shorts, index: Int, now: Watch) {
        while (!player.hasPicture || page.videos.size <= index && page.loading) {
            if (now.error != null) return
            delay(100)
        }
        val video = page.videos.getOrNull(index) ?: return
        if (video.id in shorts || downloads.saved(video.id) != null) return
        val next = Watch(video)
        val loading = scope.async(Dispatchers.IO) { runCatching { sources.loader.load(video.id) }.onFailure { log("Next Short not ready: $it") }.getOrNull() }
        next.ahead = loading
        remember(next)
        // Goes on when the user is already there.
        scope.launch {
            val details = loading.await()
            if (details == null) shorts.remove(next.id, next) else if (next.details == null) next.details = details
            // Once it is on screen, showing it has asked for the numbers already.
            if (details != null && short !== next) loadNumbers(next, visible = false)
        }
    }

    fun leaveShorts() {
        if (short == null) return
        short = null
        preparing?.cancel()
        shorts.clear()
        if (watch == null) {
            playJob?.cancel()
            player.clear()
        }
    }

    // ---- Changes on the account ----

    private fun edit(done: String?, undo: () -> Unit = {}, action: () -> Unit) {
        if (!signedIn) {
            undo()
            return go(Page.SignIn)
        }
        scope.launch {
            withContext(Dispatchers.IO) { runCatching(action) }.onSuccess { done?.let(::say) }.onFailure {
                log("Change failed: $it")
                undo()
                say(friendlyError(it))
            }
        }
    }

    fun rate(target: Watch, rating: Rating) {
        val before = target.rating
        target.rating = if (before == rating) Rating.NONE else rating
        val wanted = target.rating
        edit(null, { target.rating = before }) { sources.actions.rate(target.id, wanted) }
    }

    /** Videos that were liked from a list since the app started. YouTube's lists do not tell about earlier likes. */
    val liked = mutableStateMapOf<String, Boolean>()

    fun like(video: VideoSummary) {
        val before = liked[video.id] == true
        liked[video.id] = !before
        edit(if (before) null else "Added to Liked videos", { liked[video.id] = before }) { sources.actions.rate(video.id, if (before) Rating.NONE else Rating.LIKE) }
    }

    fun subscribe(target: Watch, on: Boolean) {
        val id = target.channelId ?: return
        val before = target.subscribed
        target.subscribed = on
        edit(if (on) "Subscribed" else "Unsubscribed", { target.subscribed = before }) { sources.actions.setSubscribed(id, on) }
    }

    fun saveForLater(video: VideoSummary) = edit("Saved to Watch later") { sources.actions.setSavedForLater(video.id, true) }

    fun notInterested(video: VideoSummary) {
        val key = video.dismissKey ?: return
        edit("Got it. Home will show fewer videos like this.") { sources.actions.notInterested(key) }
        trails.values.flatten().filterIsInstance<Page.Home>().forEach { home -> home.list.entries.removeAll { it.key == video.id } }
    }

    fun createPlaylist(choice: SaveChoice, title: String) {
        saving = null
        edit("Playlist created") {
            sources.onWebsite.createPlaylist(title.trim(), isPrivate = true, choice.videoId)
            scope.launch { ownListsAsked = false }
        }
    }

    // ---- Writing comments ----

    var draft by mutableStateOf<Draft?>(null)

    private var sendingComment = false

    fun write(watch: Watch, replyTo: Comment? = null) {
        if (!websiteSignedIn) return go(Page.Website())
        // If that one fails, its words come back, and need the place.
        if (sendingComment) return say("Your last comment is still being posted")
        draft = Draft(watch.id, replyTo)
    }

    /** What is being written here, to [replyTo] or to the video itself. */
    fun draftFor(watch: Watch, replyTo: Comment? = null) = draft?.takeIf { it.videoId == watch.id && it.replyTo?.id == replyTo?.id }

    /** Shows the comment in [list] at once, and posts it meanwhile. If YouTube refuses it, the words come back. */
    fun send(draft: Draft, watch: Watch, list: MutableList<Comment>) {
        val text = draft.text.trim()
        if (sendingComment || text.isEmpty()) return
        sendingComment = true
        draft.error = null
        draft.needsChannel = false
        this.draft = null
        // The ID of a reply begins with the ID of the comment it belongs to.
        val parent = draft.replyTo?.id?.substringBefore('.')
        fun mine(id: String, published: String) = Comment(id, owner?.handle ?: owner?.name ?: "You", text, avatarUrl = owner?.pictureUrl, published = published)
        val waiting = mine(SENDING + System.nanoTime(), "Posting...")
        list.add(0, waiting)
        scope.launch {
            val result = withContext(Dispatchers.IO) { runCatching { sources.onWebsite.post(draft.videoId, text, parent) } }
            sendingComment = false
            val place = list.indexOfFirst { it.id == waiting.id }
            result.onSuccess { id ->
                val posted = mine(id ?: "new ${System.nanoTime()}", "just now")
                // The list may have been loaded again meanwhile.
                if (place >= 0) list[place] = posted else if (list.none { it.id == posted.id }) list.add(0, posted)
                if (parent == null) watch.commentCount = watch.commentCount?.plus(1)
                say(if (parent == null) "Comment posted" else "Reply posted")
            }.onFailure {
                log("Comment failed: $it")
                if (place >= 0) list.removeAt(place)
                draft.error = friendlyError(it)
                draft.needsChannel = it is ChannelNeededException
                this@AppState.draft = draft
                websiteSignedIn = sources.website.signedIn
                say(if (parent == null) "The comment was not posted" else "The reply was not posted")
            }
        }
    }

    /** YouTube's own page for it, which the user fills in. */
    fun createChannel() {
        draft = null
        go(Page.Website("https://m.youtube.com/create_channel"))
    }

    // ---- Signing in ----

    /** Whether the user is signed in on YouTube's website inside the app. */
    var websiteSignedIn by mutableStateOf(sources.website.signedIn)
        private set

    fun websiteBegan(who: String) {
        sources.website.began(who)
        websiteSignedIn = true
    }

    /** Home is a different one now. What the user was doing goes on. */
    fun websiteDone() {
        back()
        topic = null
        topics.clear()
        topicLists.clear()
        for (each in listOf(Tab.HOME, Tab.SUBSCRIPTIONS)) trails[each]?.let { if (it.isNotEmpty()) it[0] = rootOf(each) }
        val waiting = watch ?: return
        if (waiting.refused) {
            waiting.error = null
            useOfficial(waiting)
            expanded = true
        }
    }

    /** Google's page for the code, already filled in. */
    fun codePage(code: SignInCode) = code.pageUrl + "?user_code=" + code.userCode

    var signInCode by mutableStateOf<SignInCode?>(null)
        private set
    var signInError by mutableStateOf<String?>(null)
        private set

    /** Gets a code to show and waits until the user has approved it on Google's page. */
    suspend fun signIn() {
        signInCode = null
        signInError = null
        try {
            val code = withContext(Dispatchers.IO) { sources.account.requestCode() }
            signInCode = code
            val end = System.nanoTime() + code.validSeconds * 1_000_000_000L
            while (true) {
                delay(code.secondsBetweenChecks * 1000L)
                if (System.nanoTime() > end) throw SignInException("The code has expired. Get a new one.")
                val approved = withContext(Dispatchers.IO) {
                    try {
                        sources.account.checkApproval(code)
                    } catch (e: IOException) {
                        false // A brief connection problem. The next check may work.
                    }
                }
                if (approved) break
            }
            startOver()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log("Sign-in failed: $e")
            signInError = friendlyError(e)
        }
    }

    fun signOut() {
        sources.website.signOut()
        websiteSignedIn = false
        scope.launch {
            withContext(Dispatchers.IO) { sources.account.signOut() }
            startOver()
        }
    }

    /** Signing in or out changes every list, so none of the open ones are kept. */
    private fun startOver() {
        signedIn = sources.account.signedIn
        signInCode = null
        owner = null
        topic = null
        topics.clear()
        shelf.clear()
        topicLists.clear()
        subscriptions.clear()
        playlists.clear()
        ownListsAsked = false
        trails.forEach { (tab, trail) ->
            trail.add(rootOf(tab))
            trail.removeRange(0, trail.lastIndex)
        }
        tab = Tab.HOME
    }

    // ---- Other apps ----

    fun say(text: String) = Toast.makeText(app, text, Toast.LENGTH_SHORT).show()

    fun copy(text: String) = (app.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("", text))

    fun share(context: Context, videoId: String) = shareLink(context, "https://youtu.be/$videoId")

    fun shareLink(context: Context, link: String) {
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, link)
        context.startActivity(Intent.createChooser(send, null))
    }

    /** Opens a YouTube page in the browser. Without naming one, the phone could give the link back to this app. */
    fun openInBrowser(context: Context, url: String) {
        val browser = Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_BROWSER).setData(Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(browser) }.onFailure { say("No browser was found.") }
    }

    fun openOutside(context: Context, url: String) {
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }.onFailure { say("No app can open this link.") }
    }

    /** The videos in a list, for playing it as a whole. */
    fun videosIn(entries: List<Entry>): List<VideoSummary> = entries.flatMap { if (it is Shelf) it.entries else listOf(it) }.filterIsInstance<VideoSummary>()
}

/** How the ID of a comment begins until YouTube has given it one. */
const val SENDING = "sending "
