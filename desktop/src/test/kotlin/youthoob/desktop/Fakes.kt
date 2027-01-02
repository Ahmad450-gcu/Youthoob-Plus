package youthoob.desktop

import youthoob.core.SkipKind
import youthoob.shared.Downloads
import youthoob.core.AccountOwner
import youthoob.core.CardDetails
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.util.Collections
import youthoob.core.Account
import youthoob.core.AccountActions
import youthoob.core.AudioTrack
import youthoob.core.Channel
import youthoob.core.ChannelSummary
import youthoob.core.ChannelTab
import youthoob.core.Comment
import youthoob.core.ChatMessage
import youthoob.core.CommentPage
import youthoob.core.LiveChat
import youthoob.core.Commenting
import youthoob.core.DislikeSource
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
import youthoob.core.StreamResolver
import youthoob.core.Subtitles
import youthoob.core.VideoDetails
import youthoob.core.VideoDownloader
import youthoob.core.VideoPage
import youthoob.core.VideoSource
import youthoob.core.VideoSummary
import youthoob.core.VideoTrack
import youthoob.shared.Section

class FakeSource : VideoSource {
    val loads = mutableListOf<String>()
    var failing = false
    override var isRefused = false
    override fun askAgain() { isRefused = false }

    /** Set these to answer with something else than the usual. */
    var channelPage: Channel? = null
    var mixedResults: SearchPage? = null
    val filtersUsed = mutableListOf<String>()

    override fun searchFiltered(query: String, filter: String): SearchPage {
        filtersUsed += filter
        return SearchPage(emptyList(), next = null, entries = listOf(summary("filtered")))
    }

    override fun search(query: String, kind: SearchKind) = mixedResults ?: if (kind == SearchKind.PLAYLISTS) {
        SearchPage(emptyList(), next = null, playlists = listOf(PlaylistSummary("PL1", "List of $query")))
    } else SearchPage(
        listOf(summary("a"), summary("b", isShort = true)),
        next = { SearchPage(listOf(summary("b"), summary("c")), next = null) },
        channels = listOf(ChannelSummary("UCfake", "Channel for $query")),
    )

    override fun channel(channelId: String) = channelPage ?: Channel(
        ChannelSummary(channelId, "Channel name", subscribers = 1_500), bannerUrl = null, verified = true,
        tabs = mapOf(
            ChannelTab.VIDEOS to { SearchPage(listOf(summary("v1")), next = null) },
            ChannelTab.PLAYLISTS to { SearchPage(emptyList(), next = null, playlists = listOf(PlaylistSummary("PL1", "First list"))) },
        ),
    )

    override fun channelIdOf(handle: String) = "UCfake".takeIf { handle == "@some" }
    override fun playlist(playlistId: String) = SearchPage(listOf(summary("p1"), summary("p2")), next = null)

    override fun comments(videoId: String, newestFirst: Boolean) = if (newestFirst) CommentPage(listOf(Comment("n1", "@new", "Newest one")), next = null) else CommentPage(
        listOf(Comment("c1", "@one", "See 1:05 for the best part", replyCount = 1, replies = { CommentPage(listOf(Comment("r1", "@two", "A reply")), next = null) })),
        next = { CommentPage(listOf(Comment("c1", "@one", "Repeated"), Comment("c2", "@three", "Second page")), next = null) },
        total = 1234,
    )

    var subtitlesFail = false
    override fun subtitleText(subtitles: Subtitles): String {
        check(!subtitlesFail) { "refused" }
        return "WEBVTT ${subtitles.language}\n\n00:00:05.000 --> 00:00:06.000\nGood morning\n\n00:00:30.000 --> 00:00:31.000\nGood night"
    }

    /** Real names of channels, where the lists here give another one. */
    val realNames = mutableMapOf<String, String>()
    override fun cardDetails(videoIds: List<String>) = videoIds.associateWith { CardDetails(realNames[it] ?: "Channel", realNames[it]?.let { name -> "UC-$name" } ?: "UCfake", "file:/no-picture", verified = true, viewCount = 5_000_000) }
    override fun shorts() = SearchPage(listOf(summary("s1", isShort = true), summary("s2", isShort = true)), next = { SearchPage(listOf(summary("s3", isShort = true)), next = null) })

    override fun liveChat(videoId: String) = object : LiveChat {
        private var left = 2
        override fun next() = if (left-- == 0) null else LiveChat.Batch(listOf(ChatMessage("m$left", "@fan$left", "Hello $left")), 10)
    }

    override fun suggestions(query: String) = listOf("$query one", "$query two")
    override fun videoIdFromLink(text: String) = text.substringAfter("watch?v=", "").ifEmpty { null }

    override fun load(videoId: String): VideoDetails {
        synchronized(loads) { loads += videoId }
        check(!failing) { "This video is not available" }
        return VideoDetails(
            id = videoId, title = "Title $videoId", channel = "Channel", durationSeconds = 60, isLive = false,
            // No size in the address, so the resolver does not go online to check it.
            video = listOf(1080, 720, 360).map { VideoTrack("fake://video/$it", it, "avc1", hasAudio = false) },
            audio = listOf(AudioTrack("fake://audio", 128, "opus", null, isOriginal = true)),
            hlsUrl = null, channelId = "UCfake",
            subtitles = listOf(Subtitles("http://s/en", "en", "English", automatic = false), Subtitles("http://s/ur", "ur", "Urdu", automatic = true)),
            loadPage = { VideoPage(description = "About $videoId", related = listOf(summary("r"))) },
        )
    }
}

fun summary(id: String, isShort: Boolean = false) = VideoSummary(id, "Title $id", "Channel", 60, isLive = false, isShort = isShort)

fun tempDir(): File = Files.createTempDirectory("youthoob-test").toFile().apply { deleteOnExit() }

class FakeFeeds(private val account: FakeAccount) : FeedSource {
    val loads = mutableListOf<Feed>()
    override fun owner() = if (account.signedIn) AccountOwner("Some name", "@some", null) else null
    override fun playlists() = listOf(PlaylistSummary("PLown", "Own list", isOwn = true))

    override fun load(feed: Feed): SearchPage {
        synchronized(loads) { loads += feed }
        val owner = if (account.signedIn) "my" else "public"
        return SearchPage(listOf(summary("$owner-${feed.name}")), next = { SearchPage(emptyList(), next = null) })
    }
}

class FakeActions : AccountActions {
    val sent = Collections.synchronizedList(mutableListOf<String>())
    var refusing = false

    private fun send(what: String) {
        if (refusing) throw IOException("YouTube refused")
        sent += what
    }

    override fun ratingOf(videoId: String) = Rating.NONE
    override fun isSubscribed(channelId: String) = false
    override fun setSubscribed(channelId: String, on: Boolean) = send("subscribe $channelId $on")
    override fun rate(videoId: String, rating: Rating) = send("rate $videoId $rating")
    override fun playlistsFor(videoId: String) = listOf(PlaylistChoice("WL", "Watch later", isPrivate = true, contains = false), PlaylistChoice("PLown", "Cooking", isPrivate = true, contains = false))
    override fun setInPlaylist(videoId: String, playlistId: String, on: Boolean) = send("playlist $playlistId $videoId $on")
    override fun deletePlaylist(playlistId: String) = send("delete $playlistId")
    override fun notInterested(dismissKey: String) = send("dismiss $dismissKey")
    override fun setSavedForLater(videoId: String, on: Boolean) = send("save $videoId $on")
}

class FakeCommenting : Commenting {
    val sent = Collections.synchronizedList(mutableListOf<String>())
    var refusing = false
    override var hasKey = true
    override var ready = true
    override var name: String? = "My channel"
    override fun useKey(fileText: String) { hasKey = true }
    override fun connect(openBrowser: (String) -> Unit) { ready = true }
    override fun disconnect() { ready = false; hasKey = false }
    override fun post(videoId: String, text: String, replyTo: String?): String {
        if (refusing) throw IOException("YouTube refused")
        sent += "comment $videoId ${replyTo ?: "-"} $text"
        return "new${sent.size}"
    }
    override fun createPlaylist(title: String, isPrivate: Boolean, videoId: String?) { sent += "create $title $isPrivate $videoId" }
    override fun deletePlaylist(playlistId: String) { sent += "delete $playlistId" }
}

class FakeAccount : Account {
    @Volatile override var signedIn = false
    @Volatile var problem: String? = null

    override fun requestCode() = SignInCode("ABC-DEF", "https://www.google.com/device", secondsBetweenChecks = 0, validSeconds = 60, deviceCode = "d")
    override fun checkApproval(code: SignInCode): Boolean {
        problem?.let { throw SignInException(it) }
        signedIn = true
        return true
    }
    override fun signOut() { signedIn = false }
}

fun appState(source: FakeSource, account: FakeAccount = FakeAccount(), feeds: FeedSource = FakeFeeds(account), actions: FakeActions = FakeActions(), commenting: FakeCommenting = FakeCommenting(),
    dislikes: DislikeSource = DislikeSource { 1_234 }, saveClip: (PlayableStream, Section, File) -> Unit = { _, _, _ -> },
    downloads: Downloads = Downloads(File(tempDir(), "downloads.json"), tempDir(), VideoDownloader(source))) =
    AppState(source, StreamResolver(source), SettingsStore(File(tempDir(), "settings.properties")), feeds, account, { null }, actions,
        { _, kinds -> listOf(Skip(5.0, 9.0), Skip(1.0, 3.0, SkipKind.INTRO)).filter { it.kind in kinds } }, dislikes, downloads, Uploads(File(tempDir(), "uploads.json")), commenting, saveClip, File(tempDir(), "channels.json"))
