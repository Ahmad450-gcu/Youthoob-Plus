package youthoob.android

import youthoob.core.PlaylistChoice
import youthoob.core.FilterGroup
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import youthoob.core.Channel
import youthoob.core.ChannelTab
import youthoob.core.Comment
import youthoob.core.CommentPage
import youthoob.core.Entry
import youthoob.core.PlayableStream
import youthoob.core.PlaylistSummary
import youthoob.core.Rating
import youthoob.core.SearchPage
import youthoob.core.Skip
import youthoob.core.Transcript
import youthoob.core.VideoPage
import youthoob.core.VideoSummary
import youthoob.core.VideoDetails
import youthoob.shared.Section
import kotlinx.coroutines.Deferred

/** A list that grows as the user scrolls. [first] loads its beginning. */
class Listing(/** Where the list begins, as a row and the pixels above it. */ val place: Pair<Int, Int> = 0 to 0, val first: () -> SearchPage) {
    val entries = mutableStateListOf<Entry>()
    val scroll = LazyListState(place.first, place.second)
    var next: (() -> SearchPage)? = null
    /** What was here before it was loaded again. */
    val seen = HashSet<String>()
    var started = false
    var loading by mutableStateOf(false)
    var refreshing by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    var notice by mutableStateOf<String?>(null)
    var needsAccount by mutableStateOf(false)
    var filters by mutableStateOf<List<FilterGroup>>(emptyList())
    var details by mutableStateOf<PlaylistSummary?>(null)
}

sealed interface Page {
    class Home(val list: Listing) : Page
    class Shorts : Page {
        val videos = mutableStateListOf<VideoSummary>()
        var next: (() -> SearchPage)? = null
        var loading by mutableStateOf(false)
        var error by mutableStateOf<String?>(null)
        var index by mutableIntStateOf(0)
        /** The Short to slide to, or -1. */
        var turnTo by mutableIntStateOf(-1)
        var asked = false
    }
    class Subscriptions(val list: Listing) : Page
    class You(val history: Listing) : Page
    class Feed(val title: String, val list: Listing) : Page
    class Search(val query: String, val list: Listing) : Page
    class ChannelPage(val id: String, val name: String) : Page {
        var channel by mutableStateOf<Channel?>(null)
        var tab by mutableStateOf(ChannelTab.HOME)
        val lists = androidx.compose.runtime.mutableStateMapOf<ChannelTab, Listing>()
        val orders = androidx.compose.runtime.mutableStateMapOf<ChannelTab, youthoob.core.VideoOrder>()
        var error by mutableStateOf<String?>(null)
        var subscribed by mutableStateOf<Boolean?>(null)
    }
    class Playlist(val summary: PlaylistSummary, val list: Listing) : Page
    data object Settings : Page
    data object Downloads : Page
    data object SignIn : Page
    /** Google's page, for those who are signed in already and only miss YouTube's website. */
    class Website(val address: String? = null) : Page
}

enum class Tab(val title: String) { HOME("Home"), SHORTS("Shorts"), SUBSCRIPTIONS("Subscriptions"), YOU("You") }

/** The part of the video page that is open over the suggestions. */
enum class Panel { DESCRIPTION, COMMENTS }

/** A video that plays by itself in a list. */
class Preview(val video: VideoSummary) {
    var stream by mutableStateOf<PlayableStream?>(null)
    var transcript by mutableStateOf<Transcript?>(null)
}

/** One open video. */
class Watch(val video: VideoSummary, queue: List<VideoSummary> = emptyList()) {
    /** The playlist it was opened from, or what the user lined up. */
    var queue by mutableStateOf(queue)
    val id get() = video.id
    var stream by mutableStateOf<PlayableStream?>(null)
    /** Known a little before [stream]. For a Short that comes next, long before it. */
    var details by mutableStateOf<VideoDetails?>(null)
    /** Loads [details] before the Short is shown. */
    var ahead: Deferred<VideoDetails?>? = null
    /** Whether everything around the video has been asked for. */
    var surrounded = false
    var pageAsked = false
    val since: Long = System.nanoTime()
    /** Whether suggestions follow after the last video of the queue. True when the user lined it up, and not for a playlist. */
    var goesOn = false
    var page by mutableStateOf<VideoPage?>(null)
    var error by mutableStateOf<String?>(null)
    /** The connection is gone. The video goes on by itself when it is back. */
    var offline by mutableStateOf(false)
    /** YouTube wants a sign-in from this connection. */
    var refused by mutableStateOf(false)
    /** True while YouTube's own player shows it. */
    var official by mutableStateOf(false)
    var rating by mutableStateOf(Rating.NONE)
    var subscribed by mutableStateOf<Boolean?>(null)
    var dislikes by mutableStateOf<Long?>(null)
    var panel by mutableStateOf<Panel?>(null)
    var skips: List<Skip> = emptyList()
    /** Parts that were jumped over once. Whoever goes back to one wants to see it. */
    val skipped = mutableSetOf<Skip>()
    /** The jump to tell the user about, or null once that is over. */
    var lastSkip by mutableStateOf<Skip?>(null)
    /** The part that repeats or gets saved, while one is chosen. */
    var section by mutableStateOf<Section?>(null)
    var transcript by mutableStateOf<Transcript?>(null)
    val comments = mutableStateListOf<Comment>()
    var moreComments: (() -> CommentPage)? = null
    var commentCount by mutableStateOf<Long?>(null)
    var newestComments by mutableStateOf(false)
    var commentsJob: kotlinx.coroutines.Job? = null
    var commentsState by mutableStateOf(Loading.NOT_YET)
    val title get() = stream?.details?.title?.ifEmpty { null } ?: video.title
    val channel get() = stream?.details?.channel?.ifEmpty { null } ?: video.channel
    val channelId get() = stream?.details?.channelId ?: video.channelId
}

/** A comment while it is written. It stays when the user leaves the comments, so that no words are lost. */
class Draft(val videoId: String, val replyTo: Comment?) {
    // A reply to a reply goes in the same thread, so it names the person.
    var text by mutableStateOf(if (replyTo != null && '.' in replyTo.id) "${replyTo.author} " else "")
    /** The keyboard opens once, and not again each time the comments do. */
    var greeted = false
    var error by mutableStateOf<String?>(null)
    var needsChannel by mutableStateOf(false)
}

/** The playlists to save a video in, while the user picks. */
class SaveChoice(val videoId: String) {
    var playlists by mutableStateOf<List<PlaylistChoice>?>(null)
    var error by mutableStateOf<String?>(null)
}

enum class Loading { NOT_YET, NOW, DONE, FAILED, OFF }
