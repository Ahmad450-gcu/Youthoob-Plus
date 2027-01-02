package youthoob.core

import java.util.Locale

/** Where the app gets YouTube data. Implementations must be replaceable without changing the app. */
interface VideoSource : VideoLoader {
    fun search(query: String, kind: SearchKind = SearchKind.ALL): SearchPage
    fun channel(channelId: String): Channel
    fun playlist(playlistId: String): SearchPage
    fun comments(videoId: String, newestFirst: Boolean = false): CommentPage

    /** Searches with one of the filters that came with earlier results. */
    fun searchFiltered(query: String, filter: String): SearchPage = SearchPage(emptyList(), next = null)

    /** The ID of the channel with this name, such as "@name". */
    fun channelIdOf(handle: String): String? = null

    /** A channel's videos or Shorts in the chosen order. */
    fun channelVideos(channelId: String, order: VideoOrder, tab: ChannelTab = ChannelTab.VIDEOS): SearchPage = SearchPage(emptyList(), next = null)

    /** True while YouTube refuses this connection. Nothing should then be loaded that the user did not ask for. */
    val isRefused: Boolean get() = false

    /** Stops waiting after a refusal, because the user wants to try. */
    fun askAgain() {}

    /** An endless line of Shorts to swipe through. */
    fun shorts(): SearchPage = SearchPage(emptyList(), next = null)

    /** What a feed leaves out about up to 48 videos and their channels, by video. Those that YouTube does not tell are missing. */
    fun cardDetails(videoIds: List<String>): Map<String, CardDetails> = emptyMap()

    /** Null when the video has no open chat. */
    fun liveChat(videoId: String): LiveChat? = null

    /** Downloads [subtitles] as WebVTT text. */
    fun subtitleText(subtitles: Subtitles): String
    fun suggestions(query: String): List<String>

    /** Returns the video ID when [text] is a YouTube video link, or null. */
    fun videoIdFromLink(text: String): String?
}

/** The video was deleted, is private, or never existed, so no other way of opening it can work. */
class VideoGoneException(cause: Exception) : Exception(cause.message, cause)

fun interface VideoLoader {
    fun load(videoId: String): VideoDetails

    /** Introduces the app to YouTube anew. YouTube refuses most links of about one visitor in eight. */
    fun startAfresh() {}
}

enum class SearchKind(val title: String, /** The website's own code for this filter. */ val filter: String? = null) {
    ALL("All"),
    SHORTS("Shorts", "EgIQCQ%3D%3D"),
    VIDEOS("Videos", "EgIQAQ%3D%3D"),
    RECENT("Recently uploaded", "CAISAhAB"),
    LIVE("Live", "EgJAAQ%3D%3D"),
    CHANNELS("Channels", "EgIQAg%3D%3D"),
    PLAYLISTS("Playlists", "EgIQAw%3D%3D"),
}

class SearchPage(
    val videos: List<VideoSummary>,
    /** Loads the following page. Null when there are no more results. */
    val next: (() -> SearchPage)?,
    /** What YouTube says when it has no videos of its own to show. */
    val notice: String? = null,
    val channels: List<ChannelSummary> = emptyList(),
    val playlists: List<PlaylistSummary> = emptyList(),
    /** Everything in YouTube's own order, for pages that mix videos with other things. */
    val entries: List<Entry> = emptyList(),
    val filters: List<FilterGroup> = emptyList(),
    /** What YouTube says about the playlist that these videos are from. */
    val playlist: PlaylistSummary? = null,
) {
    /**
     * For loading suggestions again. YouTube mostly repeats itself then, so this looks a little further, and puts what
     * is not in [seen] first. The rest follows. It asks YouTube, so never call it on the main thread.
     */
    fun newFirst(seen: Set<String>): SearchPage {
        if (seen.isEmpty()) return this
        val found = LinkedHashMap<String, VideoSummary>()
        videos.forEach { found.putIfAbsent(it.id, it) }
        val others = entries.filter { it !is VideoSummary }
        entries.filterIsInstance<VideoSummary>().forEach { found.putIfAbsent(it.id, it) }
        var following = next
        for (attempt in 1..3) {
            if (found.keys.count { it !in seen } >= ENOUGH_NEW) break
            val page = runCatching { following?.invoke() }.getOrNull() ?: break
            (page.videos + page.entries.filterIsInstance<VideoSummary>()).forEach { found.putIfAbsent(it.id, it) }
            following = page.next
        }
        val (old, new) = found.values.partition { it.id in seen }
        return SearchPage(new + old, following, notice, channels, playlists, if (entries.isEmpty()) emptyList() else new + others + old, filters, playlist)
    }

    private companion object {
        const val ENOUGH_NEW = 12
    }
}

data class FilterGroup(val title: String, val filters: List<Filter>)

/** [code] is null when YouTube does not offer it together with the ones already chosen. */
data class Filter(val title: String, val code: String?, val chosen: Boolean)

data class VideoSummary(
    val id: String,
    val title: String,
    val channel: String,
    val durationSeconds: Long,
    val isLive: Boolean,
    val isShort: Boolean,
    val thumbnailUrl: String? = null,
    /** Null when YouTube does not show a count. */
    val viewCount: Long? = null,
    /** YouTube's own wording, such as "3 days ago". */
    val published: String? = null,
    val channelAvatarUrl: String? = null,
    /** The first words of the description. Only in search results. */
    val snippet: String? = null,
    val channelId: String? = null,
    /** Tells YouTube that the user is not interested. Only in the user's own feeds. */
    val dismissKey: String? = null,
    /** Tells YouTube not to suggest the channel anymore. Not every feed has it. */
    val hideChannelKey: String? = null,
    /** How much of it the user has seen, from 0 to 100. Only in the user's own feeds. */
    val watchedPercent: Int = 0,
    val verified: Boolean = false,
    /** YouTube shows a note instead of the tick behind the names of musicians. */
    val isArtist: Boolean = false,
    val isMusic: Boolean = false,
    /** Such as 4K and CC. Only in search results. */
    val labels: List<String> = emptyList(),
) : Entry {
    override val key get() = id
}

/** What the card of a video shows besides the feed's own facts. */
data class CardDetails(
    /** The channel's real name. Feeds sometimes give the artist instead. */
    val channel: String = "",
    val channelId: String? = null,
    val avatarUrl: String? = null,
    val verified: Boolean = false,
    val viewCount: Long? = null,
)

data class VideoDetails(
    val id: String,
    val title: String,
    val channel: String,
    val durationSeconds: Long,
    val isLive: Boolean,
    val video: List<VideoTrack>,
    val audio: List<AudioTrack>,
    val hlsUrl: String?,
    val subtitles: List<Subtitles> = emptyList(),
    val channelId: String? = null,
    val usedBackup: Boolean = false,
    val storyboard: Storyboard? = null,
    /** The [AudioTrack.title] of the sound that the user picked. Null for the original. */
    val spoken: String? = null,
    /** The sounds inside the HLS stream, while that is what plays. Only for choosing one: they are no files to download. */
    val hlsAudio: List<AudioTrack> = emptyList(),
    /** Loads what is shown around the video. Separate because playback should not wait for it. */
    val loadPage: () -> VideoPage = { VideoPage() },
) {
    /** The languages to choose from, the original first. Empty when there is only one. */
    val languages: List<AudioTrack> get() = hlsAudio.ifEmpty { audio }.filter { it.title != null }.distinctBy { it.title }.sortedByDescending { it.isOriginal }.takeIf { it.size > 1 }.orEmpty()

    /** The [AudioTrack.title] of what is heard now. */
    val language: String? get() = pick(hlsAudio.ifEmpty { audio })?.title

    /** The best sound in the language that the user picked, and otherwise in the original one. */
    fun sound(fits: (AudioTrack) -> Boolean = { true }): AudioTrack? = pick(audio.filter(fits))

    private fun pick(all: List<AudioTrack>) = all.firstOrNull { spoken != null && it.title == spoken } ?: all.firstOrNull { it.isOriginal } ?: all.firstOrNull()
}

data class VideoPage(
    val description: String = "",
    val viewCount: Long? = null,
    val published: String? = null,
    val related: List<VideoSummary> = emptyList(),
    val channelAvatarUrl: String? = null,
    val subscribers: Long? = null,
    val likes: Long? = null,
    val chapters: List<Chapter> = emptyList(),
    /** How often viewers replayed each part, from 0 to 1. All parts are equally long. Empty when YouTube does not say. */
    val replayed: List<Float> = emptyList(),
)

data class VideoTrack(
    val url: String,
    /** YouTube's quality label, such as 1080. Not the pixel height for vertical or ultra-wide videos. */
    val quality: Int,
    val codec: String,
    /** True when sound is in the same stream. */
    val hasAudio: Boolean,
    /** Pictures a second, or 0 when not known. */
    val fps: Int = 0,
)

data class AudioTrack(
    val url: String,
    val bitrateKbps: Int,
    val codec: String,
    val language: String?,
    /** False for dubbed or descriptive tracks. */
    val isOriginal: Boolean,
    /** YouTube's own name for it, such as "Hindi original". */
    val name: String? = null,
) {
    val title get() = name ?: language?.let { Locale.forLanguageTag(it).getDisplayLanguage(Locale.ENGLISH) }?.ifBlank { language }

    companion object {
        /** YouTube ends the name of a track with a number that says what it is: "hi.4" is the original, and "en.3" and "en.10" are dubbed. */
        fun isOriginal(id: String) = id.endsWith(".4")
    }
}
