package youthoob.core

enum class VideoOrder(val title: String) { LATEST("Latest"), POPULAR("Popular"), OLDEST("Oldest") }

data class ChannelSummary(
    val id: String,
    val name: String,
    val avatarUrl: String? = null,
    val subscribers: Long? = null,
    val description: String = "",
)

data class PlaylistSummary(
    val id: String,
    val title: String,
    val channel: String = "",
    val videoCount: Long? = null,
    val thumbnailUrl: String? = null,
    /** True for the user's own, which can be private. */
    val isOwn: Boolean = false,
)

class Channel(
    val summary: ChannelSummary,
    val bannerUrl: String?,
    val verified: Boolean,
    /** Only the tabs this channel really has, each with a way to load its first page. */
    val tabs: Map<ChannelTab, () -> SearchPage>,
)

enum class ChannelTab(val title: String) {
    VIDEOS("Videos"),
    SHORTS("Shorts"),
    LIVE("Live"),
    PLAYLISTS("Playlists"),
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
