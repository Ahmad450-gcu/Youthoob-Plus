package youthoob.core

/** Lists of videos that YouTube puts together. */
enum class Feed(val title: String, val needsAccount: Boolean = false) {
    HOME("Home"),
    SUBSCRIPTIONS("Subscriptions", needsAccount = true),
    HISTORY("History", needsAccount = true),
    WATCH_LATER("Watch later", needsAccount = true),
    LIKED("Liked videos", needsAccount = true),
    MUSIC("Music"),
    GAMING("Gaming"),
    NEWS("News"),
    SPORTS("Sports"),
    LIVE("Live"),
    PODCASTS("Podcasts"),
}

/** A subject that YouTube picked for the user, such as "Sitcoms". */
class HomeTopic(val title: String, val load: () -> SearchPage)

/** The signed-in user, as YouTube shows them. The [handle] starts with an @. */
data class AccountOwner(val name: String, val handle: String?, val pictureUrl: String?)

fun interface FeedSource {
    fun load(feed: Feed): SearchPage

    /** The subjects YouTube suggests to the signed-in user. Known once Home has been loaded. */
    fun homeTopics(): List<HomeTopic> = emptyList()

    /** Who is signed in. */
    fun owner(): AccountOwner? = null

    /** The channels that the signed-in user follows. */
    fun subscribedChannels(): List<ChannelSummary> = emptyList()

    /** The signed-in user's playlists. */
    fun playlists(): List<PlaylistSummary> = emptyList()

    /** The videos in one of the user's own playlists, which can be private. */
    fun ownPlaylist(id: String): SearchPage = SearchPage(emptyList(), next = null)
}

/** The user's Google sign-in. The password is only ever typed on Google's own page. */
interface Account {
    val signedIn: Boolean

    /** Asks Google for a short code that the user enters on Google's page. */
    fun requestCode(): SignInCode

    /** Returns true once the user has approved [code], and false while Google is still waiting. */
    fun checkApproval(code: SignInCode): Boolean

    /** Forgets the sign-in here and asks Google to cancel it. */
    fun signOut()
}

enum class Rating { NONE, LIKE, DISLIKE }

/** Changes the signed-in user's YouTube account. Everything here fails when nobody is signed in. */
interface AccountActions {
    fun ratingOf(videoId: String): Rating

    /** Null when YouTube does not say. */
    fun isSubscribed(channelId: String): Boolean?
    fun setSubscribed(channelId: String, on: Boolean)
    fun rate(videoId: String, rating: Rating)
    fun setSavedForLater(videoId: String, on: Boolean)

    /** The playlists [videoId] can be saved in. */
    fun playlistsFor(videoId: String): List<PlaylistChoice>
    fun setInPlaylist(videoId: String, playlistId: String, on: Boolean)
    fun deletePlaylist(playlistId: String)

    /** Asks for fewer videos like the one with this [dismissKey]. */
    fun notInterested(dismissKey: String)
}

/** Writes comments and creates playlists. It has a sign-in of its own, because YouTube does not let the TV sign-in do this. */
interface Commenting {
    val hasKey: Boolean
    val ready: Boolean

    /** The channel that the comments come from. */
    val name: String?

    /** Keeps the key from the file that Google gave the user. */
    fun useKey(fileText: String)

    /** Opens Google's page and waits until the user has approved. */
    fun connect(openBrowser: (String) -> Unit)
    fun disconnect()

    /** Publishes a comment, or a reply when [replyTo] names one. Returns the new comment's ID when YouTube tells it. */
    fun post(videoId: String, text: String, replyTo: String? = null): String?

    /** Creates a playlist, with [videoId] in it if there is one. */
    fun createPlaylist(title: String, isPrivate: Boolean, videoId: String?)
    fun deletePlaylist(playlistId: String)
}

/** Tells YouTube what the signed-in user watches, so that their feed can learn from it. */
fun interface WatchReporter {
    /** Returns null when nobody is signed in. */
    fun begin(videoId: String): WatchReport?
}

interface WatchReport {
    fun started(at: Double)
    fun watched(from: Double, to: Double)
}

class SignInCode(
    val userCode: String,
    val pageUrl: String,
    val secondsBetweenChecks: Int,
    val validSeconds: Int,
    internal val deviceCode: String,
)

/** Keeps one secret between runs. */
interface SecretStore {
    fun read(): String?
    fun write(secret: String?)
}

class SignInException(message: String) : Exception(message)

/** YouTube only takes comments from accounts with a channel. */
class ChannelNeededException : Exception("YouTube only takes comments from accounts that have a channel. Create yours first, which is free.")
