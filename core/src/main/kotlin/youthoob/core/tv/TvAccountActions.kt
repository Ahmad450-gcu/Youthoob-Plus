package youthoob.core.tv

import youthoob.core.PlaylistChoice
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import youthoob.core.AccountActions
import youthoob.core.Rating
import youthoob.core.SignInException
import java.io.IOException

/** Subscribes, likes, and saves videos the way YouTube's TV app does. */
class TvAccountActions(private val client: TvClient, private val account: GoogleAccount) : AccountActions {

    override fun ratingOf(videoId: String): Rating {
        val page = account.withToken { client.send("next", it) { put("videoId", videoId) } }.orFail("this video")
        val button = page.json.findAll("likeButtonRenderer").filterIsInstance<JsonObject>()
            .firstOrNull { (it["target"] as? JsonObject)?.text("videoId") == videoId }
        return when (button?.text("likeStatus")) {
            "LIKE" -> Rating.LIKE
            "DISLIKE" -> Rating.DISLIKE
            else -> Rating.NONE
        }
    }

    override fun isSubscribed(channelId: String): Boolean? =
        account.withToken { client.browse(it, "browseId" to channelId) }.orFail("this channel").json
            .findAll("subscribeButtonRenderer").filterIsInstance<JsonObject>()
            .firstOrNull { it.text("channelId") == channelId }
            ?.let { (it["subscribed"] as? JsonPrimitive)?.booleanOrNull }

    override fun setSubscribed(channelId: String, on: Boolean) =
        change(if (on) "subscription/subscribe" else "subscription/unsubscribe") {
            putJsonArray("channelIds") { add(channelId) }
        }

    override fun rate(videoId: String, rating: Rating) {
        val path = when (rating) {
            Rating.LIKE -> "like/like"
            Rating.DISLIKE -> "like/dislike"
            Rating.NONE -> "like/removelike"
        }
        change(path) { putJsonObject("target") { put("videoId", videoId) } }
    }

    override fun setSavedForLater(videoId: String, on: Boolean) = setInPlaylist(videoId, "WL", on)

    override fun playlistsFor(videoId: String): List<PlaylistChoice> =
        account.withToken { client.send("playlist/get_add_to_playlist", it) { putJsonArray("videoIds") { add(videoId) } } }.orFail("your playlists").json
            .findAll("playlistAddToOptionRenderer").filterIsInstance<JsonObject>().mapNotNull {
                PlaylistChoice(
                    it.text("playlistId") ?: return@mapNotNull null, it["title"]?.plainText().orEmpty(),
                    isPrivate = it.text("privacy") == "PRIVATE", contains = it.text("containsSelectedVideos") == "ALL",
                )
            }.toList()

    override fun deletePlaylist(playlistId: String) = change("playlist/delete") { put("playlistId", playlistId) }

    override fun notInterested(dismissKey: String) = change("feedback") { putJsonArray("feedbackTokens") { add(dismissKey) } }

    override fun setInPlaylist(videoId: String, playlistId: String, on: Boolean) = change("browse/edit_playlist") {
        put("playlistId", playlistId)
        putJsonArray("actions") {
            add(buildJsonObject {
                put("action", if (on) "ACTION_ADD_VIDEO" else "ACTION_REMOVE_VIDEO_BY_VIDEO_ID")
                put(if (on) "addedVideoId" else "removedVideoId", videoId)
            })
        }
    }

    private fun change(path: String, content: kotlinx.serialization.json.JsonObjectBuilder.() -> Unit) {
        send(path, content)
    }

    private fun send(path: String, content: kotlinx.serialization.json.JsonObjectBuilder.() -> Unit): TvClient.Reply {
        val reply = account.withToken { client.send(path, it, content) }.orFail("the change")
        // Playlists answer 200 even when nothing was changed.
        val problem = reply.json.findAll("status").filterIsInstance<JsonPrimitive>().map { it.content }
            .firstOrNull { it.startsWith("STATUS_") && it != "STATUS_SUCCEEDED" }
        if (problem != null) {
            val reason = reply.json.values.flatMap { it.findAll("runs") + it.findAll("simpleText") }.firstNotNullOfOrNull { it.wording() }
            throw IOException("YouTube did not accept the change (${reason ?: "$problem, ${shapeOf(reply.json)}"}).")
        }
        return reply
    }

    private fun JsonElement.wording(): String? = when (this) {
        is JsonPrimitive -> content
        is JsonArray -> joinToString("") { (it as? JsonObject)?.text("text").orEmpty() }
        else -> null
    }?.takeIf { it.isNotBlank() }

    /** Which parts an answer has, without what they say. Safe to put in a log. */
    private fun shapeOf(json: JsonObject) = json.keys.filter { it != "responseContext" && it != "trackingParams" }.joinToString()

    private fun TvClient.Reply.orFail(what: String): TvClient.Reply {
        if (status == 401) throw SignInException("Sign in to do this.")
        if (status !in 200..299) {
            val reason = (json["error"] as? JsonObject)?.text("message")
            throw IOException("YouTube refused $what (error $status${reason?.let { ": $it" }.orEmpty()})")
        }
        return this
    }
}
