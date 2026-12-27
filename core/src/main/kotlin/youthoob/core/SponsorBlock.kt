package youthoob.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import java.io.IOException
import java.security.MessageDigest
import youthoob.core.net.Web
import youthoob.core.net.WebRequest

/** A part of a video to jump over, in seconds. */
data class Skip(val from: Double, val to: Double)

fun interface SkipSource {
    /** Paid promotion inside the video itself, in order. */
    fun sponsors(videoId: String): List<Skip>
}

/** Sponsor times that viewers have sent to the free SponsorBlock project. */
class SponsorBlock(private val address: String = "https://sponsor.ajay.app") : SkipSource {
    private val http = Web.client()

    override fun sponsors(videoId: String): List<Skip> {
        // Sends only the start of a fingerprint that many videos share, so the project cannot tell what is watched.
        val prefix = MessageDigest.getInstance("SHA-256").digest(videoId.toByteArray()).take(2).joinToString("") { "%02x".format(it) }
        val response = http.send(WebRequest("$address/api/skipSegments/$prefix?categories=%5B%22sponsor%22%5D"))
        if (response.status == 404) return emptyList()
        if (response.status != 200) throw IOException("SponsorBlock: error ${response.status}")
        return parse(response.text, videoId)
    }

    internal companion object {
        fun parse(json: String, videoId: String): List<Skip> {
            val videos = (Json.parseToJsonElement(json) as? JsonArray).orEmpty().filterIsInstance<JsonObject>()
            val segments = videos.firstOrNull { it.text("videoID") == videoId }?.get("segments") as? JsonArray
            return segments.orEmpty().filterIsInstance<JsonObject>()
                .filter { it.text("actionType") == "skip" && it.text("category") == "sponsor" }
                .mapNotNull { segment ->
                    val times = (segment["segment"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.doubleOrNull }
                    if (times.size == 2 && times[1] - times[0] >= 1) Skip(times[0], times[1]) else null
                }.sortedBy { it.from }
        }

        private fun JsonObject.text(key: String) = (this[key] as? JsonPrimitive)?.contentOrNull
    }
}
