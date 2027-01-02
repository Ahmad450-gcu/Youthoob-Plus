package youthoob.desktop

import youthoob.shared.TitleBook
import youthoob.shared.SleepTimer
import youthoob.core.HonestTitles
import youthoob.core.SkipKind
import youthoob.shared.lineUp
import youthoob.shared.HiddenChannels
import youthoob.shared.DownloadPlaylist
import youthoob.shared.Download
import youthoob.shared.Downloads
import youthoob.core.AccountOwner
import youthoob.core.HomeTopic
import androidx.compose.ui.geometry.Rect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.foundation.lazy.layout.LazyLayoutCacheWindow
import androidx.compose.foundation.ExperimentalFoundationApi
import youthoob.core.Transcript
import youthoob.core.DislikeSource
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import java.awt.Desktop
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection
import java.io.File
import java.io.IOException
import java.net.URI
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.add
import youthoob.core.Account
import youthoob.core.AccountActions
import youthoob.core.Channel
import youthoob.core.ChannelNeededException
import youthoob.core.ChannelSummary
import youthoob.core.ChannelTab
import youthoob.core.ChatMessage
import youthoob.core.Comment
import youthoob.core.CommentPage
import youthoob.core.Commenting
import youthoob.core.Feed
import youthoob.core.FeedSource
import youthoob.core.PlayableStream
import youthoob.core.PlaylistChoice
import youthoob.core.PlaylistSummary
import youthoob.core.Rating
import youthoob.core.SearchKind
import youthoob.core.SearchPage
import youthoob.core.SignInCode
import youthoob.core.SignInException
import youthoob.core.Skip
import youthoob.core.SkipSource
import youthoob.core.SponsorFinder
import youthoob.core.StreamResolver
import youthoob.core.ChannelAbout
import youthoob.core.Entry
import youthoob.core.FilterGroup
import youthoob.core.Subtitles
import youthoob.core.VideoDetails
import youthoob.core.VideoGoneException
import youthoob.core.VideoOrder
import youthoob.core.VideoPage
import youthoob.core.VideoSource
import youthoob.core.VideoSummary
import youthoob.core.VideoTrack
import youthoob.core.WatchReporter
import youthoob.core.formatDuration
import youthoob.core.friendlyError
import youthoob.shared.ChannelBook
import youthoob.shared.WatchTracker
import youthoob.shared.Section
import youthoob.shared.clipFile

sealed interface Screen {
    data object SettingsPage : Screen
    data object SignIn : Screen
    data object DownloadsPage : Screen
    data object CommentSetup : Screen

    sealed class VideoList : Screen {
        val videos = mutableStateListOf<VideoSummary>()
        /**
         * Kept here so that going back returns to the same place in the list.
         * Rows are made ready half a screen ahead, between frames, and kept for half a screen after.
         */
        @OptIn(ExperimentalFoundationApi::class)
        val scroll = LazyGridState(LazyLayoutCacheWindow(aheadFraction = 0.5f, behindFraction = 0.5f))
        var next: (() -> SearchPage)? = null
        /** False until the first page has arrived. */
        var started = false
        val channels = mutableStateListOf<ChannelSummary>()
        val playlists = mutableStateListOf<PlaylistSummary>()
        /** Everything in YouTube's own order. When this has something, it is shown instead of the lists above. */
        val entries = mutableStateListOf<Entry>()
        var filters by mutableStateOf(emptyList<FilterGroup>())
        /** What YouTube says about the open playlist. */
        var playlist by mutableStateOf<PlaylistSummary?>(null)
        val isEmpty get() = videos.isEmpty() && channels.isEmpty() && playlists.isEmpty() && entries.isEmpty()
        var notice by mutableStateOf<String?>(null)
        var loading by mutableStateOf(false)
        var error by mutableStateOf<String?>(null)
    }
    /** [filter] is one of YouTube's own, and replaces the [kind]. */
    class Results(val query: String, val kind: SearchKind = SearchKind.ALL, val filter: String? = null) : VideoList()
    /** [seen] is what was on it before, when it is loaded again. */
    class FeedPage(val feed: Feed, val seen: Set<String> = emptySet()) : VideoList()
    /** One of the subjects YouTube picked for the user, reached from Home. */
    class TopicPage(val topic: HomeTopic) : VideoList()
    class PlaylistPage(val opened: PlaylistSummary) : VideoList()
    /** The user's own playlists. */
    class Playlists : VideoList()
    /** Vertical videos one after another. [watch] is the one in the player. */
    class Shorts : VideoList() {
        var index by mutableStateOf(0)
        var watch by mutableStateOf<Watch?>(null)
        var showsComments by mutableStateOf(false)
    }
    /** The user's history and lists on one page. */
    class You : Screen {
        val history = FeedPage(Feed.HISTORY)
        val playlists = Playlists()
        val watchLater = FeedPage(Feed.WATCH_LATER)
        val liked = FeedPage(Feed.LIKED)
    }
    class TabList(val tab: ChannelTab? = null, val isSearch: Boolean = false, val load: () -> SearchPage) : VideoList()

    class ChannelPage(val channelId: String) : Screen {
        var channel by mutableStateOf<Channel?>(null)
        var tab by mutableStateOf(ChannelTab.VIDEOS)
        var orders by mutableStateOf(emptyMap<ChannelTab, VideoOrder>())
        /** What a search in this channel found. Shown in place of the open tab. */
        var found by mutableStateOf<TabList?>(null)
        /** True while the line to type in is open. */
        var searching by mutableStateOf(false)
        var query = ""
        var about by mutableStateOf<ChannelAbout?>(null)
        var showsAbout by mutableStateOf(false)
        val list get() = found ?: lists[tab]
        var lists by mutableStateOf(emptyMap<ChannelTab, TabList>())
        var error by mutableStateOf<String?>(null)
    }

    /** [queue] is the playlist the video was opened from, or what the user lined up. */
    class Watch(val videoId: String, summary: VideoSummary?, queue: List<VideoSummary> = emptyList(), val isShort: Boolean = false) : Screen {
        var queue by mutableStateOf(queue)
        var summary by mutableStateOf(summary)
        /** True when YouTube's own player shows this video, because the ad-free one could not. */
        var official by mutableStateOf(false)
        /** True when that is because YouTube refuses this internet connection. */
        var refused by mutableStateOf(false)
        /** YouTube's own player failed too, which a sign-in often cures. */
        var officialFailed by mutableStateOf(false)
        /** The links failed while playing, and new ones were already tried. */
        internal var renewed = false
        /** The queue's name, when it is a playlist. */
        var queueTitle: String? = null

        /** Whether suggestions follow after the last video of the queue. True when the user lined it up, and not for a playlist. */
        var goesOn = false
        var newestComments by mutableStateOf(false)
        val chat = mutableStateListOf<ChatMessage>()
        /** False when the livestream turned out to have no chat. */
        var hasChat by mutableStateOf(true)
        val openedAt = System.nanoTime()
        var stream by mutableStateOf<PlayableStream?>(null)
        var page by mutableStateOf(VideoPage())
        var error by mutableStateOf<String?>(null)
        var comments by mutableStateOf<CommentList?>(null)
        var rating by mutableStateOf(Rating.NONE)
        var saved by mutableStateOf(false)
        /** An estimate. Null until it is known. */
        var dislikes by mutableStateOf<Long?>(null)
        /** The part being repeated or saved, while the user works on one. */
        var section by mutableStateOf<Section?>(null)
        var savingClip by mutableStateOf(false)
        /** What is said in the video, while that is open. */
        var transcript by mutableStateOf<TranscriptPage?>(null)
        /** What is open beside the video. */
        var panel by mutableStateOf<SidePanel?>(null)
        /** True when there are words to search in. */
        val canSearchInside get() = stream?.details?.let { !it.isLive && it.subtitles.isNotEmpty() } == true
        var subtitles by mutableStateOf<Subtitles?>(null)
        var subtitleText by mutableStateOf<String?>(null)
        /** Where to go on when the video is opened again. */
        var position = 0.0
        /** Seconds until the next video starts by itself, or null when it is not about to. */
        var countdown by mutableStateOf<Int?>(null)
    }
}

/** Comments under a video, or replies under a comment. */
class CommentList(val videoId: String, internal val first: () -> CommentPage) {
    val comments = mutableStateListOf<Comment>()
    /** Replies that have been opened, by comment. */
    val threads = mutableStateMapOf<String, CommentList>()
    /** Replies the user has just written, by comment. */
    val ownReplies = mutableStateMapOf<String, List<Comment>>()
    var posting by mutableStateOf(false)
    var postError by mutableStateOf<String?>(null)
    /** The account has no channel yet, which YouTube wants for comments. */
    var needsChannel by mutableStateOf(false)
    internal var next: (() -> CommentPage)? = null
    internal var started = false
    var hasMore by mutableStateOf(true)
    var total by mutableStateOf<Long?>(null)
    var disabled by mutableStateOf(false)
    var loading by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
}

/** A short message, with buttons for the [file] it is about. */
class Message(val text: String, val file: File? = null)

/** The open transcript of a video. */
class TranscriptPage(val track: Subtitles) {
    var transcript by mutableStateOf<Transcript?>(null)
    var error by mutableStateOf<String?>(null)
    var query by mutableStateOf("")
    /** Goes up when the search box should get the keyboard. */
    var searchWanted by mutableStateOf(0)
}

/** True for the feeds that YouTube shows as a playlist. */
val Feed.isPlaylist get() = this == Feed.WATCH_LATER || this == Feed.LIKED

/** A video that plays in its place in a list. */
class Preview(val video: VideoSummary, val stream: PlayableStream, val place: VideoPlace)

/** Lists that the user made or chose. Only the others are suggestions. */
private val OwnFeeds = setOf(Feed.SUBSCRIPTIONS, Feed.HISTORY, Feed.WATCH_LATER, Feed.LIKED)

/** The playlists to save a video in, while the user picks. */
class SaveChoice(val videoId: String) {
    var playlists by mutableStateOf<List<PlaylistChoice>?>(null)
    var error by mutableStateOf<String?>(null)
}

/** How long the page must stand still before the mouse counts as pointing at something. */
private const val SCROLL_REST_NANOS = 600_000_000L

/** Everything the screens show. Must be used from the UI thread. */
class AppState(
    private val source: VideoSource,
    private val resolver: StreamResolver,
    val settings: SettingsStore,
    private val feeds: FeedSource,
    private val account: Account,
    private val watchReporter: WatchReporter,
    private val actions: AccountActions,
    private val skipSource: SkipSource,
    private val dislikeSource: DislikeSource,
    val downloads: Downloads,
    val uploads: Uploads,
    private val commenting: Commenting,
    private val saveClip: (PlayableStream, Section, File) -> Unit,
    channelFile: File,
    private val log: (String) -> Unit = {},
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val reports = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))
    private val history = mutableStateListOf<Screen>(Screen.FeedPage(Feed.HOME))
    private val prepared = LinkedHashMap<String, Prepared>()
    private val aheadTimes = ArrayDeque<Long>()
    /** Whether YouTube's own player can be used when a video cannot be loaded without it. */
    var hasOfficialPlayer = false
    private var scrolledAt = System.nanoTime() - SCROLL_REST_NANOS

    /** Notes that the user is scrolling. */
    fun scrolled() {
        scrolledAt = System.nanoTime()
        endPreview()
    }

    val screen: Screen get() = history.last()
    val canGoBack: Boolean get() = history.size > 1

    /** The video in the player. It can go on in the corner while another screen is open. */
    var playing by mutableStateOf<Screen.Watch?>(null)
        private set
    val isMini: Boolean get() = playing.let { it != null && it !== screen && it !== (screen as? Screen.Shorts)?.watch }

    /** A short message at the bottom of the window, such as "Added to queue". */
    var toast: String?
        get() = message?.text
        set(value) { message = value?.let { Message(it) } }
    var message by mutableStateOf<Message?>(null)
    /** The video whose playlists are being chosen. */
    var saving by mutableStateOf<SaveChoice?>(null)
    var showsShortcuts by mutableStateOf(false)

    /** Where the user has dragged the mini player. */
    var miniSpot by mutableStateOf(MiniSpot())

    /** Closes the menu that lies over the page, while there is one. */
    var closeMenu: (() -> Unit)? = null

    /** Goes up when the search box should get the keyboard. */
    var searchWanted by mutableStateOf(0)
    /** Shorts to show in a row on the home page. */
    val shelf = mutableStateListOf<VideoSummary>()
    private var shelfLoading = false
    /** The video that plays silently under the mouse. */
    var preview by mutableStateOf<Preview?>(null)
        private set

    var signedIn by mutableStateOf(account.signedIn)
        private set
    /** Known subscriptions, by channel. */
    val subscriptions = mutableStateMapOf<String, Boolean>()
    /** Why the last change to the account did not work. */
    var actionError by mutableStateOf<String?>(null)
        private set
    private val changing = mutableSetOf<String>()
    /** The channels in the side menu. */
    val channels = mutableStateListOf<ChannelSummary>()

    /** True while the user writes, so that letters do not work as shortcuts. */
    var typing by mutableStateOf(false)

    /** True when the video takes the full width of the window. */
    var theater by mutableStateOf(false)

    /** Whether the video is as wide as the window. In Cinema that is the usual way, and [theater] is the exception. */
    val wideVideo get() = theater != (settings.current.layout == LayoutChoice.CINEMA)

    var signInCode by mutableStateOf<SignInCode?>(null)
        private set
    var signInError by mutableStateOf<String?>(null)
        private set

    fun back() {
        actionError = null
        if (canGoBack) history.removeLast()
        playOpenScreen()
    }

    private fun playOpenScreen() {
        (screen as? Screen.Watch ?: (screen as? Screen.Shorts)?.watch)?.let { playing = it }
    }

    /** Leaves the video's page. The video goes on in the corner. */
    fun minimize() {
        while (screen is Screen.Watch && canGoBack) history.removeLast()
    }

    /** Opens the page of the video in the corner. */
    fun expand() {
        val watch = playing ?: return
        history.remove(watch)
        history.add(watch)
    }

    fun closePlayer() {
        playing = null
    }

    /** Opens a feed, or loads it again when it is already open. Home always starts a new trail for Back. */
    fun openFeed(feed: Feed) {
        val current = screen as? Screen.FeedPage
        when {
            feed == Feed.HOME -> {
                val home = (history.first() as Screen.FeedPage).takeIf { current?.feed != Feed.HOME }
                beginWith(home ?: Screen.FeedPage(Feed.HOME, seen = current?.let { old -> old.videos.mapTo(old.seen.toHashSet()) { it.id } }.orEmpty()))
            }
            current?.feed == feed -> history[history.lastIndex] = Screen.FeedPage(feed)
            else -> history.add(Screen.FeedPage(feed))
        }
    }

    fun openSignIn() {
        if (screen != Screen.SignIn) history.add(Screen.SignIn)
    }

    /** Gets a code to show and waits until the user has approved it on Google's page. */
    suspend fun signIn() {
        signInCode = null
        signInError = null
        try {
            val code = withContext(Dispatchers.IO) { account.requestCode() }
            signInCode = code
            val end = System.nanoTime() + code.validSeconds * 1_000_000_000L
            while (true) {
                delay(code.secondsBetweenChecks * 1000L)
                if (System.nanoTime() > end) throw SignInException("The code has expired. Get a new one.")
                val approved = withContext(Dispatchers.IO) {
                    try {
                        account.checkApproval(code)
                    } catch (e: IOException) {
                        false // A brief connection problem. The next check may work.
                    }
                }
                if (approved) break
            }
            website?.closeWindow()
            startOver()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log("Sign-in failed: $e")
            signInError = friendlyError(e)
        }
    }

    private var website: Website? = null
    /** Whether the user is signed in on YouTube's website inside the app. Null where the app has no website. */
    var websiteSignedIn by mutableStateOf<Boolean?>(null)
        private set

    fun useWebsite(website: Website) {
        this.website = website
        websiteSignedIn = website.signedIn
    }

    /** One window for both of Google's questions: first who the user is, then whether the app may show their lists. */
    fun signInInside() {
        val code = signInCode
        website?.signIn(code?.let { it.pageUrl + "?user_code=" + it.userCode }, code?.userCode) { scope.launch { websiteSignedIn = website?.signedIn; refreshCommenting() } }
    }

    /** YouTube's own page for it, which the user fills in. */
    fun createChannel() {
        website?.signIn("https://www.youtube.com/create_channel") { }
    }

    /** Opens Google's page in a window. A video that waits for it in YouTube's own player then starts again. */
    fun signInToWebsite() {
        website?.signIn { done ->
            scope.launch {
                websiteSignedIn = website?.signedIn
                refreshCommenting()
                if (done) showWebsiteHome()
                val watch = playing ?: return@launch
                if (!done || !watch.official && watch.error == null) return@launch
                watch.official = false
                watch.error = null
                // The player notices the change only once the page has shown it.
                delay(100)
                if (watch === playing && watch.stream == null) useOfficial(watch)
            }
        }
    }

    /** Home is a different one now. Everything else stays as it is. */
    private fun showWebsiteHome() {
        topics.clear()
        topicsWanted = false
        val home = history.first()
        if (home is Screen.FeedPage && home.feed == Feed.HOME) history[0] = Screen.FeedPage(Feed.HOME)
        if (screen is Screen.FeedPage) loadTopics()
    }

    /** The sign-in to offer on a video that failed, or null where it would not help. */
    fun signInFor(watch: Screen.Watch): (() -> Unit)? = ::signInToWebsite.takeIf { watch.officialFailed && websiteSignedIn == false }

    fun signOutOfWebsite() {
        website?.signOut()
        websiteSignedIn = website?.signedIn
        refreshCommenting()
    }

    fun signOut() {
        signOutOfWebsite()
        scope.launch {
            withContext(Dispatchers.IO) { account.signOut() }
            startOver()
        }
    }

    /** Signing in or out changes every feed, so none of the open ones are kept. */
    private fun startOver() {
        signedIn = account.signedIn
        signInCode = null
        subscriptions.clear()
        channels.clear()
        uploads.clear()
        book.clear()
        topics.clear()
        topicsWanted = false
        owner = null
        actionError = null
        beginWith(Screen.FeedPage(Feed.HOME))
    }

    /** Forgets the way back. There is an open screen at every moment. */
    private fun beginWith(screen: Screen) {
        history.add(screen)
        history.removeRange(0, history.lastIndex)
    }

    fun openSettings() {
        if (screen != Screen.SettingsPage) history.add(Screen.SettingsPage)
    }

    /** The playlist that Downloads shows, or null for everything. */
    var downloadPlaylist by mutableStateOf<DownloadPlaylist?>(null)

    fun openDownloads() {
        if (screen != Screen.DownloadsPage) history.add(Screen.DownloadsPage)
    }

    fun download(watch: Screen.Watch, quality: Int) {
        val details = watch.stream?.details ?: return
        val summary = VideoSummary(
            details.id, details.title, details.channel, details.durationSeconds, isLive = false, isShort = watch.summary?.isShort == true,
            thumbnailUrl = watch.summary?.thumbnailUrl ?: "https://i.ytimg.com/vi/${details.id}/hqdefault.jpg",
            channelId = details.channelId,
        )
        downloads.start(summary, quality)
    }

    /** Sponsor times for the video, or none when nobody has sent any or they cannot be loaded. */
    suspend fun partsToSkip(videoId: String, kinds: Set<SkipKind>): List<Skip> = withContext(Dispatchers.IO) {
        runCatching { skipSource.parts(videoId, kinds) }.onFailure { log("Sponsor times failed: $it") }.getOrDefault(emptyList())
    }

    /** Sponsors found by what is said, for videos where nobody marked them. */
    suspend fun findSponsors(watch: Screen.Watch): List<Skip> {
        val details = watch.stream?.details ?: return emptyList()
        val description = withTimeoutOrNull(10_000) { snapshotFlow { watch.page.description }.first { it.isNotEmpty() } }.orEmpty()
        return withContext(Dispatchers.IO) { runCatching { SponsorFinder.listen(source, details, description) } }
            .onSuccess { log("Sponsors found by listening: ${it.joinToString { part -> "${part.from.toInt()}-${part.to.toInt()}" }.ifEmpty { "none" }}") }
            .onFailure { log("Listening for sponsors failed: $it") }.getOrDefault(emptyList())
    }

    /** Starts working on a part of the video around [position], or stops. */
    fun toggleSection(watch: Screen.Watch, position: Double, duration: Double) {
        if (watch.stream?.details?.isLive != false || duration < 2) return
        watch.section = if (watch.section != null) null else Section.around(position, duration)
    }

    fun saveClip(watch: Screen.Watch) {
        val section = watch.section ?: return
        val stream = watch.stream ?: return
        if (watch.savingClip) return
        if (section.to - section.from > Section.LONGEST_CLIP) {
            toast = "A clip can be up to 5 minutes long"
            return
        }
        watch.savingClip = true
        val file = newFile("Clips", watch, section.from, if (stream.quality == 0) "m4a" else "mp4")
        scope.launch {
            withContext(Dispatchers.IO) { runCatching { saveClip(stream, section, file) } }
                .onSuccess { message = Message("Clip saved", file) }
                .onFailure {
                    log("Clip failed: $it")
                    toast = "The clip could not be saved"
                }
            watch.savingClip = false
        }
    }

    fun saveScreenshot(watch: Screen.Watch, player: PlayerController) {
        if (watch.stream == null || watch.stream?.quality == 0) return
        val file = newFile("Screenshots", watch, player.playback.position, "png")
        player.saveScreenshot(file) { saved -> if (saved) message = Message("Screenshot saved", file) else toast = "The screenshot could not be saved" }
    }

    private fun newFile(folder: String, watch: Screen.Watch, seconds: Double, type: String) =
        clipFile(File(downloads.folder, folder), watch.stream?.details?.title.orEmpty(), seconds, type)

    suspend fun loadDislikes(watch: Screen.Watch) {
        if (watch.dislikes != null) return
        withContext(Dispatchers.IO) { runCatching { dislikeSource.dislikes(watch.videoId) } }
            .onSuccess { watch.dislikes = it }.onFailure { log("Dislikes failed: $it") }
    }

    fun dislikesOf(watch: Screen.Watch): Long? = watch.dislikes.takeIf { settings.current.showDislikes }

    /** Opens what is said in the video, ready to be searched. */
    /** Opens [panel] beside the video, or closes it when it is open. Null brings the suggestions back. */
    fun showPanel(watch: Screen.Watch, panel: SidePanel?) {
        watch.transcript = null
        watch.panel = panel.takeIf { it != watch.panel }
    }

    fun toggleTranscript(watch: Screen.Watch) {
        if (watch.transcript != null) watch.transcript = null else openTranscript(watch)
    }

    fun openTranscript(watch: Screen.Watch, chosen: Subtitles? = null) {
        val stream = watch.stream ?: return
        watch.panel = null
        val open = watch.transcript
        if (open != null && open.error == null && (chosen == null || chosen == open.track)) {
            open.searchWanted++
            return
        }
        val track = chosen ?: watch.subtitles ?: spokenIn(stream.details.subtitles)
        if (track == null || stream.details.isLive) {
            toast = "This video has no subtitles to search in"
            return
        }
        val page = TranscriptPage(track)
        page.query = open?.query.orEmpty()
        page.searchWanted = 1
        watch.transcript = page
        val shown = watch.subtitleText.takeIf { watch.subtitles == track }
        scope.launch {
            withContext(Dispatchers.IO) { runCatching { Transcript.parse(shown ?: source.subtitleText(track)) } }
                .onSuccess { page.transcript = it }.onFailure {
                    log("Transcript failed: $it")
                    page.error = "The transcript could not be loaded."
                }
        }
    }

    /** The subtitles in the video's own language. YouTube makes automatic ones only in that language, and people write better ones. */
    private fun spokenIn(tracks: List<Subtitles>): Subtitles? {
        fun Subtitles.main() = language.substringBefore('-')
        val automatic = tracks.firstOrNull { it.automatic } ?: return tracks.firstOrNull { it.main() == "en" } ?: tracks.firstOrNull()
        return tracks.firstOrNull { !it.automatic && it.main() == automatic.main() } ?: automatic
    }

    /** Looks for new videos and followed channels. Returns the videos to tell the user about. */
    suspend fun checkSubscriptions(): List<VideoSummary> {
        if (!signedIn) return emptyList()
        val latest = withContext(Dispatchers.IO) { runCatching { feeds.load(Feed.SUBSCRIPTIONS).videos } }
            .onFailure { log("Subscriptions check failed: $it") }.getOrNull() ?: return emptyList()
        val followed = withContext(Dispatchers.IO) { runCatching { feeds.subscribedChannels() } }
            .onFailure { log("Channel list failed: $it") }.getOrNull()
        if (!signedIn) return emptyList()
        if (followed != null) {
            channels.clear()
            channels += followed
            followed.forEach { book.learn(it.name, it.id, it.avatarUrl) }
            followed.forEach { if (it.id !in subscriptions) subscriptions[it.id] = true }
        }
        return uploads.add(latest)
    }

    /** Opens a pasted YouTube link, or searches for the text. */
    fun submit(text: String) {
        val query = text.trim()
        if (query.isEmpty()) return
        val videoId = source.videoIdFromLink(query)
        if (videoId != null) return openVideo(videoId, null)
        if (Regex("^https://(www\\.)?youtube\\.com/(channel/|playlist\\?)").containsMatchIn(query)) return openLink(query)
        val results = Screen.Results(query)
        history.add(results)
        loadMore(results)
    }

    /** Repeats the open search for another kind of result. */
    fun changeKind(results: Screen.Results, kind: SearchKind) {
        if (kind == results.kind && results.filter == null || screen !== results) return
        history[history.lastIndex] = Screen.Results(results.query, kind).also(::loadMore)
    }

    fun useFilter(results: Screen.Results, filter: String) {
        if (screen === results) history[history.lastIndex] = Screen.Results(results.query, filter = filter).also(::loadMore)
    }

    /** Changes the tab, and keeps the tabs where they are on the screen. */
    fun openTab(page: Screen.ChannelPage, tab: ChannelTab) {
        val from = page.list
        page.found = null
        page.searching = false
        page.tab = tab
        keepPlace(from, page.list)
    }

    private fun keepPlace(from: Screen.VideoList?, to: Screen.VideoList?) {
        if (from == null || to == null || from === to) return
        // The first item is the channel's heading, and the second one is the row of tabs.
        val past = from.scroll.firstVisibleItemIndex > 0
        to.scroll.requestScrollToItem(if (past) 1 else 0, if (past) 0 else from.scroll.firstVisibleItemScrollOffset)
    }

    fun sortTab(page: Screen.ChannelPage, tab: ChannelTab, code: String) {
        val load = page.channel?.sorted ?: return
        val from = page.list
        page.lists += tab to Screen.TabList(tab) { load(tab, code) }
        keepPlace(from, page.list)
    }

    fun searchChannel(page: Screen.ChannelPage, query: String) {
        val search = page.channel?.search ?: return
        if (query.isBlank()) return
        page.query = query
        val from = page.list
        page.found = Screen.TabList(isSearch = true) { search(query.trim()) }
        keepPlace(from, page.found)
    }

    fun showAbout(page: Screen.ChannelPage) {
        page.showsAbout = true
        val load = page.channel?.about ?: return
        if (page.about == null) scope.launch {
            page.about = withContext(Dispatchers.IO) { runCatching { load() } }.onFailure { log("About failed: $it") }.getOrNull()
        }
    }

    /** Opens the channel with this name, such as "@name". */
    fun openHandle(handle: String) {
        scope.launch {
            val id = withContext(Dispatchers.IO) { runCatching { source.channelIdOf(handle) } }.onFailure { log("Channel could not be looked up: $it") }.getOrNull()
            if (id != null) openChannel(id) else openInBrowser("https://www.youtube.com/$handle")
        }
    }

    fun openChannel(channelId: String) {
        if ((screen as? Screen.ChannelPage)?.channelId == channelId) return
        val page = Screen.ChannelPage(channelId)
        history.add(page)
        loadChannel(page)
    }

    fun loadChannel(page: Screen.ChannelPage) {
        page.error = null
        checkSubscription(page.channelId)
        scope.launch {
            try {
                val channel = withContext(Dispatchers.IO) { source.channel(page.channelId) }
                page.lists = channel.tabs.mapValues { Screen.TabList(it.key, load = it.value) }
                page.tab = channel.tabs.keys.firstOrNull() ?: ChannelTab.VIDEOS
                page.channel = channel
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log("Channel failed: $e")
                page.error = friendlyError(e)
            }
        }
    }

    fun openPlaylist(playlist: PlaylistSummary) {
        history.add(Screen.PlaylistPage(playlist))
    }

    /** Opens a link from a description or comment: videos and channels here, anything else in the browser. */
    fun openLink(url: String) {
        val videoId = source.videoIdFromLink(url)
        val channelId = Regex("^https://(?:www\\.)?youtube\\.com/channel/(UC[\\w-]+)").find(url)?.groupValues?.get(1)
        val playlistId = Regex("^https://(?:www\\.)?youtube\\.com/playlist\\?(?:.*&)?list=([\\w-]+)").find(url)?.groupValues?.get(1)
        val handle = Regex("^https://(?:www\\.)?youtube\\.com/(@[^/?#]+)/?$").find(url)?.groupValues?.get(1)
        when {
            url.startsWith("#") -> submit(url)
            handle != null -> openHandle(handle)
            videoId != null -> openVideo(videoId, null)
            channelId != null -> openChannel(channelId)
            playlistId != null -> openPlaylist(PlaylistSummary(playlistId, ""))
            url.startsWith("https://") || url.startsWith("http://") ->
                runCatching { Desktop.getDesktop().browse(URI(url)) }.onFailure { log("Link could not be opened: $it") }
        }
    }

    fun loadMore(results: Screen.VideoList) {
        if (results.loading || results.started && results.next == null) return
        results.loading = true
        results.error = null
        scope.launch {
            try {
                val known = results.videos.mapTo(HashSet()) { it.id }
                results.channels.mapTo(known) { it.id }
                results.playlists.mapTo(known) { it.id }
                val knownEntries = results.entries.mapTo(HashSet()) { it.key }
                // Some pages hold nothing new, so look a little further before stopping.
                for (attempt in 1..5) {
                    val next = results.next
                    val page = withContext(Dispatchers.IO) { if (next != null) next() else firstPage(results) }
                    val suggested = results is Screen.TopicPage || results is Screen.FeedPage && results.feed !in OwnFeeds
                    val new = page.videos.filter { known.add(it.id) && !(suggested && hiddenChannels.has(complete(it))) }
                    val newChannels = page.channels.filter { known.add(it.id) }
                    val newPlaylists = page.playlists.filter { known.add(it.id) }
                    results.videos += new
                    new.forEach { book.learn(it.channel, it.channelId, it.channelAvatarUrl, it.verified) }
                    results.channels += newChannels
                    results.playlists += newPlaylists
                    val newEntries = page.entries.filter { knownEntries.add(it.key) }
                    results.entries += newEntries
                    if (page.filters.isNotEmpty()) results.filters = page.filters
                    page.playlist?.let { results.playlist = it }
                    results.next = page.next
                    results.started = true
                    page.notice?.let { results.notice = it }
                    if (results is Screen.Shorts && results.watch == null) showShort(results, 0)
                    if (results is Screen.Shorts) scope.launch {
                        book.find(new)
                        skipHidden(results)
                    }
                    if (new.isNotEmpty() || newEntries.isNotEmpty() || newChannels.isNotEmpty() || newPlaylists.isNotEmpty() || page.next == null) break
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log("List failed: $e")
                if (e is SignInException) signedIn = withContext(Dispatchers.IO) { account.signedIn }
                results.error = friendlyError(e)
            } finally {
                results.loading = false
            }
            if (results is Screen.Shorts && results.error == null && results.index >= results.videos.size - 4) loadMore(results)
        }
    }

    val sleep = SleepTimer()
    val titles = TitleBook(scope, log) { HonestTitles().of(it) }

    /** While this is on, nothing that is watched goes into the history of the account. It ends with the app. */
    var incognito by mutableStateOf(false)
        private set

    fun switchIncognito() {
        incognito = !incognito
        toast = if (incognito) "You're incognito. What you watch is not added to your history." else "Incognito is off"
    }

    val hiddenChannels = HiddenChannels(File(channelFile.absoluteFile.parentFile, "hidden channels.json"))
    private val book = ChannelBook(channelFile, scope, source::cardDetails, { source.isRefused }, log)

    /** Asks for the picture of the channel, unless it is known. Call it for videos on screen only. */
    fun wantDetails(video: VideoSummary) {
        if (video.channelAvatarUrl == null) book.want(video)
    }

    /** [video] with everything that is known about its channel by now. */
    fun complete(video: VideoSummary) = book.complete(video)

    /** True while the picture of the channel may still come. */
    fun awaitsPicture(video: VideoSummary) = video.channelAvatarUrl == null && book.isWaiting(video)

    /** The subjects YouTube suggests to this user, as buttons above Home. */
    val topics = mutableStateListOf<HomeTopic>()
    private var topicsWanted = false

    fun loadTopics() {
        if (!signedIn || topicsWanted) return
        topicsWanted = true
        scope.launch {
            val found = withContext(Dispatchers.IO) { runCatching { feeds.homeTopics() } }.onFailure { log("Topics failed: $it") }.getOrDefault(emptyList())
            if (signedIn && topics.isEmpty()) topics += found
        }
    }

    fun openTopic(topic: HomeTopic) {
        val page = Screen.TopicPage(topic)
        if (screen is Screen.TopicPage) history[history.lastIndex] = page else history.add(page)
    }

    /** Who is signed in, once YouTube has said so. */
    var owner by mutableStateOf<AccountOwner?>(null)
        private set
    val accountPicture get() = owner?.pictureUrl

    suspend fun loadOwner() {
        owner = if (!signedIn) null else withContext(Dispatchers.IO) { runCatching { feeds.owner() } }.onFailure { log("Account failed: $it") }.getOrNull()
    }

    /** Where the search box is, so that a click anywhere else can close it. */
    var searchArea = Rect.Zero
    var searching by mutableStateOf(false)
    /** Goes up when the search box should close. */
    var searchLeft by mutableIntStateOf(0)
        private set

    fun leaveSearch() {
        if (searching) searchLeft++
    }

    /** Fills the row of Shorts on the home page. */
    fun loadShelf() {
        if (shelfLoading || shelf.isNotEmpty() || settings.current.hideShorts) return
        shelfLoading = true
        scope.launch {
            val found = withContext(Dispatchers.IO) { runCatching { source.shorts().videos } }.onFailure { log("Shorts failed: $it") }.getOrDefault(emptyList())
            val named = found.filter { it.title.isNotEmpty() }
            book.find(named)
            shelf += named.filterNot { hiddenChannels.has(complete(it)) }
            shelfLoading = false
        }
    }

    /** Opens the Shorts player with [first] on top, then [others], then whatever YouTube suggests. */
    fun openShorts(first: VideoSummary? = null, others: List<VideoSummary> = emptyList()) {
        if (first == null && screen is Screen.Shorts) return
        val page = Screen.Shorts()
        if (first != null) page.videos += (listOf(first) + others.dropWhile { it.id != first.id }.filter { it.isShort && it.id != first.id })
        history.add(page)
        if (first != null) showShort(page, 0) else playing = null
        loadMore(page)
    }

    /** Plays the Short at [index] and gets the one after it ready. */
    fun showShort(page: Screen.Shorts, index: Int) {
        val video = page.videos.getOrNull(index) ?: return
        page.index = index
        val watch = Screen.Watch(video.id, video, isShort = true)
        page.watch = watch
        if (screen === page) playing = watch
        actionError = null
        loadVideo(watch)
        if (page.showsComments) loadComments(watch)
        if (index >= page.videos.size - 4) loadMore(page)
        if (!source.isRefused) page.videos.getOrNull(index + 1)?.let { prepare(it.id) }
    }

    /** Shows the next Short, or the last one again for a [step] of -1. */
    fun moveShort(step: Int) {
        val page = screen as? Screen.Shorts ?: return
        showShort(page, page.index + step)
    }

    fun openPlaylists() {
        if (screen !is Screen.Playlists) history.add(Screen.Playlists())
    }

    fun openYou() {
        if (screen !is Screen.You) history.add(Screen.You())
    }

    /** Lines [video] up as the last one, or right after the one that is playing. Starts it in the corner when nothing is. */
    fun addToQueue(video: VideoSummary, next: Boolean = false) {
        val now = playing?.takeIf { !it.isShort }
        if (now == null) {
            if (screen is Screen.Shorts) back()
            val watch = Screen.Watch(video.id, video, listOf(video))
            watch.goesOn = true
            playing = watch
            loadVideo(watch)
        } else {
            val details = now.stream?.details
            val current = now.summary ?: VideoSummary(now.videoId, details?.title.orEmpty(), details?.channel.orEmpty(), details?.durationSeconds ?: 0, isLive = false, isShort = false)
            if (now.queue.isEmpty()) now.goesOn = true
            now.queue = now.queue.ifEmpty { listOf(current) }.lineUp(video, now.videoId, next)
        }
        toast = if (next) "Plays next" else "Added to queue"
    }

    fun removeFromQueue(watch: Screen.Watch, video: VideoSummary) {
        watch.queue = watch.queue.filter { it.id != video.id }
    }

    fun saveForLater(video: VideoSummary) = edit("Saved to Watch later") { actions.setSavedForLater(video.id, true) }

    fun downloadShort(watch: Screen.Watch) {
        if (watch.stream == null) return
        download(watch, settings.current.quality)
        toast = "Downloading. See Downloads in the menu."
    }

    fun downloadLater(video: VideoSummary) {
        downloads.start(video, settings.current.quality)
        toast = "Downloading. See Downloads in the menu."
    }

    fun copyLink(videoId: String) = copy("https://youtu.be/$videoId")
    fun copyPlaylistLink(playlistId: String) = copy("https://www.youtube.com/playlist?list=$playlistId")

    private fun copy(link: String) {
        val copied = runCatching { Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(link), null) }.isSuccess
        toast = if (copied) "Link copied to clipboard" else "The link could not be copied"
    }

    /** Takes [video] out of the open lists and tells YouTube. */
    fun notInterested(video: VideoSummary) {
        val key = video.dismissKey ?: return
        history.filterIsInstance<Screen.VideoList>().forEach { list -> list.videos.removeAll { it.id == video.id } }
        edit("Got it. Home will show fewer videos like this.") { actions.notInterested(key) }
    }

    /** Takes everything of the video's channel out of the suggestions, and tells YouTube where it lets us. */
    fun hideChannel(video: VideoSummary) {
        hiddenChannels.hide(video)
        history.filterIsInstance<Screen.VideoList>().filter { it is Screen.TopicPage || it is Screen.FeedPage && it.feed !in OwnFeeds }.forEach { list -> list.videos.removeAll { hiddenChannels.has(complete(it)) } }
        (screen as? Screen.Shorts)?.let { page ->
            val current = page.videos.getOrNull(page.index)
            skipHidden(page)
            if (current?.id == video.id) moveShort(1)
        }
        shelf.removeAll { hiddenChannels.has(complete(it)) }
        toast = "${video.channel} will not be suggested anymore. You can undo this in Settings."
        val key = video.hideChannelKey ?: return
        scope.launch(Dispatchers.IO) { runCatching { actions.notInterested(key) }.onFailure { log("Hiding a channel on YouTube failed: $it") } }
    }

    /** Takes the Shorts of hidden channels out of those that are still to come. */
    private fun skipHidden(page: Screen.Shorts) {
        val now = page.index
        val gone = page.videos.filterIndexed { place, video -> place > now && hiddenChannels.has(complete(video)) }.toSet()
        if (gone.isNotEmpty()) page.videos.removeAll(gone)
        if (page.videos.size - now < 4) loadMore(page)
    }

    /** Reports are made on YouTube's own page, where the user can choose the reason. */
    fun report(videoId: String) = openInBrowser("https://www.youtube.com/watch?v=$videoId")

    fun chooseSaving(videoId: String) {
        if (!signedIn) return openSignIn()
        val choice = SaveChoice(videoId)
        saving = choice
        scope.launch {
            withContext(Dispatchers.IO) { runCatching { actions.playlistsFor(videoId) } }
                .onSuccess { choice.playlists = it }.onFailure { log("Playlists failed: $it"); choice.error = friendlyError(it) }
        }
    }

    fun setInPlaylist(choice: SaveChoice, playlist: PlaylistChoice, on: Boolean) {
        fun show(value: Boolean) {
            choice.playlists = choice.playlists?.map { if (it.id == playlist.id) it.copy(contains = value) else it }
        }
        show(on)
        edit(if (on) "Saved to ${playlist.title}" else "Removed from ${playlist.title}", undo = { show(!on) }) { actions.setInPlaylist(choice.videoId, playlist.id, on) }
    }

    fun createPlaylist(title: String, isPrivate: Boolean, videoId: String?) {
        if (title.isBlank()) return
        saving = null
        edit("Playlist created", done = { reloadPlaylists() }) { commenting.createPlaylist(title.trim(), isPrivate, videoId) }
    }

    /** For those who have not done the setup that Google asks for. */
    fun createPlaylistOnYouTube(videoId: String?) {
        saving = null
        openInBrowser(if (videoId != null) "https://www.youtube.com/watch?v=$videoId" else "https://www.youtube.com/feed/playlists")
    }

    fun deletePlaylist(playlist: PlaylistSummary) {
        edit("Playlist deleted", done = {
            if ((screen as? Screen.PlaylistPage)?.opened?.id == playlist.id) back()
            reloadPlaylists()
        }) { if (commentsReady) commenting.deletePlaylist(playlist.id) else actions.deletePlaylist(playlist.id) }
    }

    fun removeFromPlaylist(page: Screen.PlaylistPage, video: VideoSummary) {
        page.videos.remove(video)
        edit("Removed from ${listTitle(page)}", undo = { page.videos.add(0, video) }) { actions.setInPlaylist(video.id, page.opened.id, false) }
    }

    private fun reloadPlaylists() {
        if (screen is Screen.Playlists) history[history.lastIndex] = Screen.Playlists()
    }

    /** Changes something in the account and says how it went. */
    private fun edit(message: String, undo: () -> Unit = {}, done: () -> Unit = {}, send: () -> Unit) {
        if (!signedIn) {
            undo()
            return openSignIn()
        }
        scope.launch {
            withContext(Dispatchers.IO) { runCatching(send) }.onSuccess {
                toast = message
                done()
            }.onFailure {
                log("Account change failed: $it")
                undo()
                toast = friendlyError(it)
            }
        }
    }

    /** Loads the comments again in the other order. */
    fun sortComments(watch: Screen.Watch, newestFirst: Boolean) {
        if (watch.newestComments == newestFirst) return
        watch.newestComments = newestFirst
        val total = watch.comments?.total
        watch.comments = null
        loadComments(watch)
        watch.comments?.total = total
    }

    fun changeOrder(page: Screen.ChannelPage, order: VideoOrder) {
        val tab = page.tab
        if ((page.orders[tab] ?: VideoOrder.LATEST) == order) return
        page.orders += tab to order
        val from = page.list
        page.lists += tab to Screen.TabList(tab) { source.channelVideos(page.channelId, order, tab) }
        keepPlace(from, page.list)
    }

    /** Adds new messages to the chat until the livestream closes. */
    suspend fun followChat(watch: Screen.Watch) {
        try {
            val chat = withContext(Dispatchers.IO) { source.liveChat(watch.videoId) }
            var problems = 0
            while (chat != null) {
                val batch = try {
                    withContext(Dispatchers.IO) { chat.next() }.also { problems = 0 } ?: break
                } catch (e: IOException) {
                    if (++problems > 5) throw e
                    delay(3_000)
                    continue
                }
                val known = watch.chat.mapTo(HashSet()) { it.id }
                watch.chat += batch.messages.filter { known.add(it.id) }
                if (watch.chat.size > MAX_CHAT) watch.chat.removeRange(0, watch.chat.size - MAX_CHAT)
                delay(batch.waitMillis)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log("Chat failed: $e")
        }
        if (watch.chat.isEmpty()) watch.hasChat = false
    }

    /** Starts a preview of [video] at [place], unless something is already playing. */
    suspend fun startPreview(video: VideoSummary, place: VideoPlace) {
        if (preview?.video?.id == video.id || playing != null || video.isLive || video.isShort || !settings.current.hoverPreviews) return
        if (!mayPrepareAhead(video.id)) return
        val stream = runCatching { prepare(video.id).stream.await() }.getOrNull() ?: return
        currentCoroutineContext().ensureActive()
        if (playing == null) preview = Preview(video, stream, place)
    }

    /** Whether previews have sound. As on YouTube, the choice holds for the next ones too. */
    var previewSound by mutableStateOf(false)
    var previewCaptions by mutableStateOf(false)

    /** The subtitles of a preview, in the language that is spoken. Null if there are none. */
    suspend fun previewSubtitles(preview: Preview): String? {
        val track = spokenIn(preview.stream.details.subtitles) ?: return null
        return withContext(Dispatchers.IO) { runCatching { source.subtitleText(track) }.onFailure { log("Subtitles failed: $it") }.getOrNull() }
    }

    /** True while the mouse is on the video itself, which is a window of its own and hides what is below it. */
    var pointerOnVideo by mutableStateOf(false)

    fun endPreview(of: Preview? = preview) {
        if (preview === of) preview = null
    }

    private fun firstPage(list: Screen.VideoList) = when (list) {
        is Screen.Playlists -> SearchPage(emptyList(), next = null, playlists = feeds.playlists())
        is Screen.Shorts -> source.shorts()
        is Screen.Results -> list.filter?.let { source.searchFiltered(list.query, it) } ?: source.search(list.query, list.kind)
        is Screen.FeedPage -> feeds.load(list.feed).newFirst(list.seen)
        is Screen.TopicPage -> list.topic.load()
        is Screen.PlaylistPage -> if (list.opened.isOwn) feeds.ownPlaylist(list.opened.id) else source.playlist(list.opened.id)
        is Screen.TabList -> list.load()
    }

    suspend fun suggestions(text: String): List<String> =
        withContext(Dispatchers.IO) { runCatching { source.suggestions(text) }.getOrDefault(emptyList()) }

    fun openVideo(videoId: String, summary: VideoSummary?) {
        // Videos opened from a playlist keep playing through it.
        val watch = watch(videoId, summary, when (val from = screen) {
            is Screen.PlaylistPage -> from.videos.toList()
            is Screen.FeedPage -> if (from.feed.isPlaylist) from.videos.toList() else playing?.queue.orEmpty()
            is Screen.DownloadsPage -> downloadPlaylist?.let { list -> downloads.videosOf(list).map { it.video } } ?: playing?.queue.orEmpty()
            is Screen.Watch -> from.queue
            else -> playing?.queue.orEmpty()
        })
        watch.goesOn = watch.queue.isNotEmpty() && playing?.let { it.goesOn && it.queue === watch.queue } == true
        if (watch.queue.isNotEmpty()) watch.queueTitle = listTitle(screen) ?: playing?.queueTitle
        actionError = null
        preview = null
        history.add(watch)
        playing = watch
        loadVideo(watch)
    }

    private fun listTitle(screen: Screen) = when (screen) {
        is Screen.PlaylistPage -> (screen.playlist?.title ?: screen.opened.title)
        is Screen.FeedPage -> screen.feed.title.takeIf { screen.feed.isPlaylist }
        is Screen.DownloadsPage -> downloadPlaylist?.name
        else -> null
    }

    /** Plays these one after the other. */
    fun playAll(videos: List<VideoSummary>, title: String) {
        val first = videos.firstOrNull() ?: return
        openVideo(first.id, first)
        playing?.queue = videos
        playing?.queueTitle = title
    }

    /** Plays the videos of an open list in a random order. */
    fun shuffle(list: Screen.VideoList) {
        val videos = list.videos.shuffled()
        val first = videos.firstOrNull() ?: return
        openVideo(first.id, first)
        playing?.queue = videos
    }

    private fun watch(videoId: String, summary: VideoSummary?, queue: List<VideoSummary>) =
        Screen.Watch(videoId, summary, queue.takeIf { list -> list.any { it.id == videoId } }.orEmpty())

    private fun playNextInCorner(watch: Screen.Watch, next: VideoSummary) {
        val following = watch(next.id, next, watch.queue)
        following.queueTitle = watch.queueTitle
        following.goesOn = following.queue.isNotEmpty() && watch.goesOn
        playing = following
        loadVideo(following)
    }

    /** What plays after [watch]: the rest of its playlist, or the first suggestion that was not just watched. */
    fun nextAfter(watch: Screen.Watch): VideoSummary? {
        if (watch.isShort) return null
        watch.queue.getOrNull(watch.queue.indexOfFirst { it.id == watch.videoId } + 1)?.let { return it }
        if (watch.queue.isNotEmpty() && !watch.goesOn) return null
        val seen = history.filterIsInstance<Screen.Watch>().mapTo(HashSet()) { it.videoId } + watch.videoId
        return watch.page.related.firstOrNull { !hiddenChannels.has(complete(it)) && it.id !in seen && !it.isLive && !it.isShort }
    }

    fun playNext(watch: Screen.Watch) {
        val next = nextAfter(watch) ?: return
        if (screen === watch) openVideo(next.id, next) else if (playing === watch) playNextInCorner(watch, next)
    }

    fun loadComments(watch: Screen.Watch) {
        if (watch.comments == null) watch.comments = CommentList(watch.videoId) { source.comments(watch.videoId, watch.newestComments) }.also(::loadMore)
    }

    /** Opens or closes the replies to [comment]. */
    fun toggleReplies(list: CommentList, comment: Comment) {
        val replies = comment.replies ?: return
        if (list.threads.remove(comment.id) == null) list.threads[comment.id] = CommentList(list.videoId, replies).also(::loadMore)
    }

    fun loadMore(list: CommentList) {
        if (list.loading || !list.hasMore) return
        list.loading = true
        list.error = null
        scope.launch {
            try {
                val load = if (list.started) list.next!! else list.first
                val page = withContext(Dispatchers.IO) { load() }
                val known = list.comments.mapTo(HashSet()) { it.id }
                list.comments += page.comments.filter { known.add(it.id) }
                if (!list.started) {
                    list.total = page.total ?: list.total
                    list.disabled = page.disabled
                }
                list.started = true
                list.next = page.next
                list.hasMore = page.next != null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log("Comments failed: $e")
                list.error = friendlyError(e)
            } finally {
                list.loading = false
            }
        }
    }

    /** Publishes [text] under the video, or as a reply. Calls [onPosted] once YouTube has accepted it. */
    fun postComment(list: CommentList, text: String, replyTo: Comment?, onPosted: () -> Unit) {
        val content = text.trim()
        if (!commentsReady) return openCommentSetup()
        if (content.isEmpty() || list.posting) return
        // The ID of a reply begins with the ID of the comment it belongs to.
        val parent = replyTo?.id?.substringBefore('.')
        list.posting = true
        list.postError = null
        list.needsChannel = false
        scope.launch {
            try {
                val id = withContext(Dispatchers.IO) { commenting.post(list.videoId, content, parent) }
                val posted = Comment(id ?: "new ${System.nanoTime()}", "You", content, published = "just now")
                if (parent == null) {
                    list.comments.add(0, posted)
                    list.total = list.total?.plus(1)
                } else {
                    list.ownReplies[replyTo.id] = list.ownReplies[replyTo.id].orEmpty() + posted
                }
                onPosted()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log("Comment failed: $e")
                list.postError = friendlyError(e)
                list.needsChannel = e is ChannelNeededException
                websiteSignedIn = website?.signedIn
                refreshCommenting()
            } finally {
                list.posting = false
            }
        }
    }

    var commentsReady by mutableStateOf(commenting.ready)
        private set
    var hasCommentKey by mutableStateOf(commenting.hasKey)
        private set
    /** The channel that comments come from. */
    var commentName by mutableStateOf(commenting.name)
        private set
    var connectingComments by mutableStateOf(false)
        private set
    var commentSetupError by mutableStateOf<String?>(null)
        private set

    private fun refreshCommenting() {
        commentsReady = commenting.ready
        hasCommentKey = commenting.hasKey
        commentName = commenting.name
    }

    fun openCommentSetup() {
        // The key from Google is only for where the app has no website.
        if (website != null) return signInToWebsite()
        commentSetupError = null
        if (screen != Screen.CommentSetup) history.add(Screen.CommentSetup)
    }

    fun useCommentKey(file: File) {
        commentSetupError = runCatching { commenting.useKey(file.readText()) }.exceptionOrNull()?.message
        refreshCommenting()
    }

    /** Opens Google's page and waits for the user. Cancelling it stops the wait. */
    suspend fun connectComments() {
        connectingComments = true
        commentSetupError = null
        try {
            runInterruptible(Dispatchers.IO) { commenting.connect(::openInBrowser) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log("Commenting could not be set up: $e")
            commentSetupError = friendlyError(e)
        } finally {
            connectingComments = false
            refreshCommenting()
        }
    }

    fun disconnectComments() {
        commenting.disconnect()
        refreshCommenting()
    }

    fun openInBrowser(address: String) {
        runCatching { Desktop.getDesktop().browse(URI(address)) }.onFailure { log("Browser could not be opened: $it") }
    }

    /** Opens the video on youtube.com with [comment] at the top. Google offers apps no way to like a comment. */
    fun likeCommentInBrowser(videoId: String, comment: Comment) = openInBrowser("https://www.youtube.com/watch?v=$videoId&lc=${comment.id}")

    /** Opens the video on youtube.com, with [text] ready to paste. */
    fun commentInBrowser(videoId: String, text: String) {
        runCatching {
            Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(text), null)
            Desktop.getDesktop().browse(URI("https://www.youtube.com/watch?v=$videoId"))
        }.onFailure { log("Browser could not be opened: $it") }
    }

    /** Shows [track], or nothing, and does the same for later videos. */
    fun pickSubtitles(watch: Screen.Watch, track: Subtitles?) {
        settings.update { it.copy(subtitles = track?.language.orEmpty()) }
        showSubtitles(watch, track)
    }

    fun toggleSubtitles(watch: Screen.Watch) {
        val tracks = watch.stream?.details?.subtitles.orEmpty()
        pickSubtitles(watch, if (watch.subtitles != null) null else tracks.firstOrNull { it.language.startsWith("en") } ?: tracks.firstOrNull())
    }

    private fun showSubtitles(watch: Screen.Watch, track: Subtitles?) {
        watch.subtitles = track
        watch.subtitleText = null
        if (track == null) return
        scope.launch {
            val text = withContext(Dispatchers.IO) { runCatching { source.subtitleText(track) } }
            if (watch.subtitles != track) return@launch
            text.onSuccess { watch.subtitleText = it }.onFailure {
                log("Subtitles failed: $it")
                watch.subtitles = null
                actionError = "The subtitles could not be loaded."
            }
        }
    }

    private fun checkSubscription(channelId: String) {
        if (!signedIn || channelId in subscriptions) return
        scope.launch {
            withContext(Dispatchers.IO) { runCatching { actions.isSubscribed(channelId) } }
                .onSuccess { if (it != null && channelId !in subscriptions) subscriptions[channelId] = it }
                .onFailure { log("Subscription check failed: $it") }
        }
    }

    private fun checkRating(watch: Screen.Watch) {
        if (!signedIn) return
        scope.launch {
            withContext(Dispatchers.IO) { runCatching { actions.ratingOf(watch.videoId) } }
                .onSuccess { if (watch.rating == Rating.NONE && "rating ${watch.videoId}" !in changing) watch.rating = it }
                .onFailure { log("Rating check failed: $it") }
        }
    }

    fun toggleSubscription(channelId: String) {
        val on = subscriptions[channelId] != true
        change("channel $channelId", { subscriptions[channelId] = on }, { subscriptions[channelId] = !on }) {
            actions.setSubscribed(channelId, on)
            scope.launch { checkSubscriptions() }
        }
    }

    /** Sets [rating], or takes it back when it is already set. */
    fun rate(watch: Screen.Watch, rating: Rating) {
        val before = watch.rating
        val after = if (before == rating) Rating.NONE else rating
        change("rating ${watch.videoId}", { watch.rating = after }, { watch.rating = before }) { actions.rate(watch.videoId, after) }
    }

    fun toggleSaved(watch: Screen.Watch) {
        val on = !watch.saved
        change("saved ${watch.videoId}", { watch.saved = on }, { watch.saved = !on }) { actions.setSavedForLater(watch.videoId, on) }
    }

    /** Shows a change at once, sends it, and takes it back when YouTube refuses. One change at a time for each [subject]. */
    private fun change(subject: String, show: () -> Unit, undo: () -> Unit, send: () -> Unit) {
        if (!signedIn) return openSignIn()
        if (!changing.add(subject)) return
        actionError = null
        show()
        scope.launch {
            try {
                withContext(Dispatchers.IO) { send() }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log("Account change failed: $e")
                undo()
                actionError = friendlyError(e)
                if (e is SignInException) signedIn = withContext(Dispatchers.IO) { account.signedIn }
            } finally {
                changing -= subject
            }
        }
    }

    /** Tries the ad-free player again, even when YouTube refused a moment ago. */
    fun retry(watch: Screen.Watch) {
        source.askAgain()
        prepared.remove(watch.videoId)
        watch.renewed = false
        loadVideo(watch)
    }

    fun openOutside(watch: Screen.Watch) {
        runCatching { Desktop.getDesktop().browse(URI("https://www.youtube.com/watch?v=${watch.videoId}")) }.onFailure { log("Browser could not be opened: $it") }
    }

    /** The player could not go on. New links often help, and otherwise YouTube's own player does. */
    fun playbackFailed(message: String, linksFailed: Boolean) {
        // YouTube can end that sign-in by itself.
        websiteSignedIn = website?.signedIn
        val watch = playing ?: return
        when {
            !linksFailed || watch.official || downloads.saved(watch.videoId) != null -> {
                if (watch.official) watch.officialFailed = true
                watch.official = false
                watch.error = message
            }
            !watch.renewed -> {
                watch.renewed = true
                prepared.remove(watch.videoId)
                loadVideo(watch)
            }
            hasOfficialPlayer -> useOfficial(watch)
            else -> watch.error = message
        }
    }

    private fun useOfficial(watch: Screen.Watch) {
        watch.refused = source.isRefused
        watch.stream = null
        watch.official = true
        if (watch.summary != null) loadAround(watch)
    }

    /** Fills in what the page says about a video that only YouTube's own player has opened. */
    fun nameOfficial(watch: Screen.Watch, videoId: String, title: String, channel: String) {
        if (watch.videoId != videoId || watch.summary != null) return
        watch.summary = VideoSummary(videoId, title, channel, 0, isLive = false, isShort = watch.isShort)
        loadAround(watch)
    }

    /** Finds something to watch next. A search still works while videos are refused. */
    private fun loadAround(watch: Screen.Watch) {
        val video = watch.summary ?: return
        if (watch.page.related.isNotEmpty() || watch.isShort) return
        scope.launch {
            val found = withContext(Dispatchers.IO) { runCatching { source.search("${video.channel} ${video.title}", SearchKind.VIDEOS).videos } }
                .onFailure { log("Related videos failed: $it") }.getOrDefault(emptyList())
            if (watch.official) watch.page = VideoPage(viewCount = video.viewCount, published = video.published, related = found.filter { it.id != video.id })
        }
    }

    fun loadVideo(watch: Screen.Watch) {
        watch.error = null
        watch.stream = null
        watch.official = false
        scope.launch {
            try {
                val prepared = prepare(watch.videoId)
                val stream = prepared.stream.await()
                watch.stream = stream
                launch { switchIfRefused(watch, stream, prepared) }
                stream.details.channelId?.let(::checkSubscription)
                checkRating(watch)
                val language = settings.current.subtitles
                if (language.isNotEmpty()) {
                    val tracks = stream.details.subtitles.filter { it.language.substringBefore('-') == language.substringBefore('-') }
                    showSubtitles(watch, tracks.firstOrNull { !it.automatic } ?: tracks.firstOrNull())
                }
                // Playback matters more than the text and suggestions around it, so a failure here is not an error.
                watch.page = withContext(Dispatchers.IO) { runCatching { stream.details.loadPage() } }
                    .onFailure { log("Page around the video failed: $it") }.getOrDefault(VideoPage())
                book.learn(stream.details.channel, stream.details.channelId, watch.page.channelAvatarUrl)
                watch.page.related.forEach { book.learn(it.channel, it.channelId, it.channelAvatarUrl, it.verified) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log("Video failed: $e")
                if (hasOfficialPlayer && !isGone(e) && !isOffline(e)) useOfficial(watch) else watch.error = friendlyError(e)
            }
        }
    }

    /** Moves to other links when YouTube turns out to refuse the ones already playing. */
    private suspend fun switchIfRefused(watch: Screen.Watch, stream: PlayableStream, prepared: Prepared) {
        try {
            val confirmed = prepared.confirmed.await()
            if (watch.stream === stream && confirmed !== stream) watch.stream = confirmed
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log("Links could not be confirmed: $e")
        }
    }

    /** Reports what is watched until the video closes. Does nothing while signed out or switched off. */
    suspend fun reportWatching(watch: Screen.Watch, player: PlayerController) {
        val tracker = WatchTracker(watch.videoId, watchReporter, reports, log)
        // What was opened incognito stays out of the history, also when incognito ends before the video does.
        var hidden = false
        try {
            while (true) {
                delay(1_000)
                val now = player.playback
                if (player.playingId == watch.videoId) {
                    watch.position = if (now.ended || now.duration - now.position < 5) 0.0 else now.position
                }
                val playing = !now.paused && !now.waiting && !now.ended && player.playingId == watch.videoId
                if (incognito) hidden = true
                if (sleep.isOver() && !now.paused) {
                    player.togglePause()
                    toast = "Sleep timer: the video is paused"
                }
                if (signedIn && settings.current.reportWatching && !hidden) {
                    tracker.update(now.position, now.speed, playing)
                } else {
                    tracker.stop()
                }
            }
        } finally {
            tracker.finish()
        }
    }

    /** Changes the quality of the open video and remembers it for later videos. */
    fun changeQuality(watch: Screen.Watch, quality: Int) {
        settings.update { it.copy(quality = quality) }
        select(watch, watch.stream?.details ?: return, quality)
    }

    /** Changes to another of the languages that the video has, for this video only. */
    fun changeLanguage(watch: Screen.Watch, title: String) {
        val stream = watch.stream ?: return
        select(watch, stream.details.copy(spoken = title), settings.current.quality)
    }

    private fun select(watch: Screen.Watch, details: VideoDetails, quality: Int) {
        scope.launch {
            try {
                watch.stream = withContext(Dispatchers.IO) { resolver.select(details, quality) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log("Video failed: $e")
                watch.error = friendlyError(e)
            }
        }
    }

    /** Gets a video ready before it is clicked, so it starts sooner. */
    suspend fun prepareAhead(videoId: String) {
        // While the page scrolls, videos pass under a mouse that is not pointing at them.
        delay(250)
        while (System.nanoTime() - scrolledAt < SCROLL_REST_NANOS) delay(100)
        if (mayPrepareAhead(videoId)) prepare(videoId)
    }

    /** Keeps the app from asking YouTube for many videos that are never opened, which can make it refuse them all. */
    private fun mayPrepareAhead(videoId: String): Boolean {
        val now = System.currentTimeMillis()
        if (reusable(videoId, now) != null) return true
        if (source.isRefused) return false
        while (aheadTimes.isNotEmpty() && now - aheadTimes.first() > AHEAD_PERIOD_MS) aheadTimes.removeFirst()
        if (aheadTimes.size >= MAX_AHEAD) return false
        aheadTimes.addLast(now)
        return true
    }

    /** What is known about the video already, while its links still work. Those of livestreams change sooner. */
    private fun reusable(videoId: String, now: Long): Prepared? =
        prepared[videoId]?.takeIf { now - it.createdAt < if (it.isLive) LIVE_LIFETIME_MS else PREPARED_LIFETIME_MS }

    /** Hears about a livestream that may be opened soon. */
    @Volatile var onLiveReady: ((PlayableStream.Hls) -> Unit)? = null

    private fun prepare(videoId: String): Prepared {
        val now = System.currentTimeMillis()
        downloads.saved(videoId)?.let { saved ->
            val stream = CompletableDeferred<PlayableStream>(savedStream(saved))
            return Prepared(stream, stream, now, settings.current.quality)
        }
        val quality = settings.current.quality
        val known = reusable(videoId, now)
        if (known != null && known.quality == quality) return known
        val stream = scope.async(Dispatchers.IO) {
            // Only the size changed, so the links that YouTube already gave will do.
            (known?.let { resolver.begin(it.stream.await().details, quality) } ?: resolver.start(videoId, quality)).also {
                val kind = if (it is PlayableStream.Hls) "HLS" else "direct"
                if (it is PlayableStream.Hls && it.details.isLive) onLiveReady?.invoke(it)
                log("Links ready in ${System.currentTimeMillis() - now} ms ($kind${if (it.details.usedBackup) ", backup" else ""})")
            }
        }
        val confirmed = scope.async(Dispatchers.IO) {
            val first = stream.await()
            resolver.confirm(first, quality).also { if (it !== first) log("Links refused, switching to ${it::class.simpleName}") }
        }
        val result = Prepared(stream, confirmed, known?.createdAt ?: now, quality)
        prepared[videoId] = result
        if (prepared.size > MAX_PREPARED) prepared.remove(prepared.keys.first())
        stream.invokeOnCompletion { error ->
            if (error != null) scope.launch { if (prepared[videoId]?.startedWith(stream) == true) prepared.remove(videoId) }
        }
        return result
    }

    /** Plays the file on this computer. The text around it still comes from YouTube when there is internet. */
    private fun savedStream(saved: Download): PlayableStream {
        val video = saved.video
        val details = VideoDetails(
            video.id, video.title, video.channel, video.durationSeconds, isLive = false,
            video = listOf(VideoTrack(saved.file.absolutePath, saved.quality, "", hasAudio = true)), audio = emptyList(), hlsUrl = null,
            channelId = video.channelId, loadPage = { source.load(video.id).loadPage() },
        )
        return PlayableStream.Direct(details, saved.quality, saved.file.absolutePath, audioUrl = null)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private class Prepared(first: Deferred<PlayableStream>, val confirmed: Deferred<PlayableStream>, val createdAt: Long, val quality: Int) {
        private val unconfirmed = first
        /** The first links until the check is done, and then whichever passed it. */
        val stream: Deferred<PlayableStream> get() = confirmed.takeIf { it.isCompleted && it.getCompletionExceptionOrNull() == null } ?: unconfirmed
        val isLive get() = unconfirmed.isCompleted && unconfirmed.getCompletionExceptionOrNull() == null && unconfirmed.getCompleted().details.isLive
        fun startedWith(stream: Deferred<PlayableStream>) = unconfirmed === stream
    }

    private fun isGone(error: Throwable) = generateSequence(error) { it.cause }.any { it is VideoGoneException }

    private fun isOffline(error: Throwable) = generateSequence(error) { it.cause }.any {
        it is java.net.ConnectException || it is java.net.UnknownHostException || it is java.nio.channels.UnresolvedAddressException
    }

    private companion object {
        /** YouTube's links work for about six hours. */
        const val PREPARED_LIFETIME_MS = 3 * 3600_000L
        const val LIVE_LIFETIME_MS = 10 * 60_000L
        const val MAX_PREPARED = 40
        const val AHEAD_PERIOD_MS = 5 * 60_000L
        const val MAX_AHEAD = 20
        const val MAX_CHAT = 200
    }
}
