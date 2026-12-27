package youthoob.core

/** A named part of a video. */
data class Chapter(val title: String, val startSeconds: Long, val pictureUrl: String? = null)

/** Small pictures from the whole video, many on each page, as YouTube shows them above the timeline. */
class Storyboard(
    private val pages: List<String>, private val columns: Int, private val rows: Int,
    val width: Int, val height: Int, private val total: Int, private val millisPerPicture: Int,
) {
    /** One picture: the page it is on, and its top left corner there. */
    data class Picture(val pageUrl: String, val x: Int, val y: Int)

    /** How many pictures there are. */
    val count get() = minOf(total, pages.size * columns * rows)

    fun at(seconds: Double): Picture? = if (millisPerPicture <= 0) null else picture((seconds * 1000 / millisPerPicture).toInt())

    fun picture(index: Int): Picture? {
        if (count <= 0) return null
        val place = index.coerceIn(0, count - 1)
        val onPage = place % (columns * rows)
        return Picture(pages[place / (columns * rows)], onPage % columns * width, onPage / columns * height)
    }
}

enum class ChatRole { VIEWER, MEMBER, MODERATOR, OWNER }

data class ChatMessage(
    val id: String, val author: String, val text: String, val avatarUrl: String? = null, val role: ChatRole = ChatRole.VIEWER,
    /** What a Super Chat cost, in YouTube's wording. */
    val amount: String? = null,
)

/** The chat beside a livestream. */
interface LiveChat {
    /** New messages since the last call, and how long to wait before the next one. Null when the chat has ended. */
    fun next(): Batch?

    class Batch(val messages: List<ChatMessage>, val waitMillis: Long)
}

/** One of the user's playlists, as a place to save a video in. */
data class PlaylistChoice(val id: String, val title: String, val isPrivate: Boolean, val contains: Boolean)
