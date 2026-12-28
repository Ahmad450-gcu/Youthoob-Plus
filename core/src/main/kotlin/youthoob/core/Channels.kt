package youthoob.core

enum class VideoOrder(val title: String) { LATEST("Latest"), POPULAR("Popular"), OLDEST("Oldest") }

/** One thing in a list that YouTube mixes, such as search results. */
sealed interface Entry {
    val key: String
}

/** The tick behind a channel's name. YouTube gives musicians one with a note. */
enum class ChannelMark { NONE, VERIFIED, ARTIST }

data class ChannelSummary(
    val id: String,
    val name: String,
    val avatarUrl: String? = null,
    val subscribers: Long? = null,
    val description: String = "",
    /** The name with an @. */
    val handle: String? = null,
    val mark: ChannelMark = ChannelMark.NONE,
) : Entry {
    override val key get() = id
}

data class PlaylistSummary(
    val id: String,
    val title: String,
    val channel: String = "",
    val videoCount: Long? = null,
    val thumbnailUrl: String? = null,
    /** True for the user's own, which can be private. */
    val isOwn: Boolean = false,
    /** An album or single, whose videos YouTube calls songs. */
    val isAlbum: Boolean = false,
    /** The color of the picture, as 0xRRGGBB. */
    val color: Int? = null,
    val channelId: String? = null,
    val channelAvatarUrl: String? = null,
    val views: Long? = null,
    val description: String = "",
) : Entry {
    override val key get() = id
}

/** A row with a title of its own. */
class Shelf(
    val title: String,
    val entries: List<Entry>,
    val pictureUrl: String? = null,
    /** What a click on the title opens. */
    val playlist: PlaylistSummary? = null,
    val tab: ChannelTab? = null,
    val canPlayAll: Boolean = false,
) : Entry {
    override val key get() = "shelf $title"
}

/** The video that a channel puts first on its page. */
class Trailer(val video: VideoSummary, val description: String) : Entry {
    override val key get() = "trailer ${video.id}"
}

/** Something that a channel wrote. */
class Post(
    val id: String,
    val author: ChannelSummary,
    val published: String?,
    val text: String,
    val pictures: List<String> = emptyList(),
    val video: VideoSummary? = null,
    val choices: List<String> = emptyList(),
    /** YouTube's own wording, such as "63K". */
    val likes: String? = null,
    val comments: String? = null,
) : Entry {
    override val key get() = id
}

class Channel(
    val summary: ChannelSummary,
    val bannerUrl: String?,
    val verified: Boolean,
    /** Only the tabs this channel really has, each with a way to load its first page. */
    val tabs: Map<ChannelTab, () -> SearchPage>,
    val videoCount: Long? = null,
    val link: ChannelLink? = null,
    /** Such as "and 6 more links". */
    val moreLinks: String? = null,
    val about: (() -> ChannelAbout)? = null,
    /** Searches in this channel. */
    val search: ((String) -> SearchPage)? = null,
    /** Loads a tab in the order of one of the filters that came with it. */
    val sorted: ((ChannelTab, String) -> SearchPage)? = null,
)

data class ChannelLink(val title: String, val address: String, val url: String, val iconUrl: String? = null)

class ChannelAbout(
    val description: String,
    val links: List<ChannelLink>,
    val address: String?,
    /** YouTube's own wording, such as "Joined May 14, 2024". */
    val country: String?,
    val joined: String?,
    val subscribers: String?,
    val videos: String?,
    val views: String?,
)

/** In the order that the app falls back to. The website decides the real one. */
enum class ChannelTab(val title: String) {
    HOME("Home"),
    VIDEOS("Videos"),
    SHORTS("Shorts"),
    LIVE("Live"),
    RELEASES("Releases"),
    PODCASTS("Podcasts"),
    COURSES("Courses"),
    SHOWS("Shows"),
    PLAYLISTS("Playlists"),
    POSTS("Posts");

    /** Whether its videos can be shown in the order of [VideoOrder]. */
    val hasOrders get() = this == VIDEOS || this == SHORTS || this == LIVE
}

class CommentPage(
    val comments: List<Comment>,
    val next: (() -> CommentPage)?,
    /** Only on the first page, and only when YouTube shows it. */
    val total: Long? = null,
    val disabled: Boolean = false,
)

class Comment(
    val id: String,
    val author: String,
    val text: String,
    val authorId: String? = null,
    val avatarUrl: String? = null,
    val published: String? = null,
    val likes: Long = 0,
    val pinned: Boolean = false,
    /** Liked by the channel that made the video. */
    val hearted: Boolean = false,
    val byCreator: Boolean = false,
    val replyCount: Int = 0,
    val replies: (() -> CommentPage)? = null,
)

data class Subtitles(
    val url: String,
    val language: String,
    val name: String,
    /** Made by YouTube's speech recognition. */
    val automatic: Boolean,
)
