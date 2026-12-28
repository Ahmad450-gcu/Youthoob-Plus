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

/** What the viewers marked, with SponsorBlock's own names. */
enum class SkipKind(val code: String, val notice: String) {
    SPONSOR("sponsor", "Sponsor skipped"),
    /** Moving titles and other openings that say nothing. */
    INTRO("intro", "Intro skipped"),
    /** Requests to like and to subscribe. */
    REMINDER("interaction", "Reminder skipped"),
}

/** A part of a video to jump over, in seconds. */
data class Skip(val from: Double, val to: Double, val kind: SkipKind = SkipKind.SPONSOR)

fun interface SkipSource {
    /** The parts of these [kinds], in order. */
    fun parts(videoId: String, kinds: Set<SkipKind>): List<Skip>
}

/** The start of a fingerprint that many videos share, so that a service cannot tell which one is watched. */
internal fun fingerprint(videoId: String) = MessageDigest.getInstance("SHA-256").digest(videoId.toByteArray()).take(2).joinToString("") { "%02x".format(it) }

/** Times that viewers have sent to the free SponsorBlock project. */
class SponsorBlock(private val address: String = "https://sponsor.ajay.app") : SkipSource {
    private val http = Web.client()

    override fun parts(videoId: String, kinds: Set<SkipKind>): List<Skip> {
        if (kinds.isEmpty()) return emptyList()
        val names = kinds.joinToString("%2C") { "%22${it.code}%22" }
        val response = http.send(WebRequest("$address/api/skipSegments/${fingerprint(videoId)}?categories=%5B$names%5D"))
        if (response.status == 404) return emptyList()
        if (response.status != 200) throw IOException("SponsorBlock: error ${response.status}")
        return parse(response.text, videoId)
    }

    internal companion object {
        fun parse(json: String, videoId: String): List<Skip> {
            val videos = (Json.parseToJsonElement(json) as? JsonArray).orEmpty().filterIsInstance<JsonObject>()
            val segments = videos.firstOrNull { it.text("videoID") == videoId }?.get("segments") as? JsonArray
            return segments.orEmpty().filterIsInstance<JsonObject>()
                .filter { it.text("actionType") == "skip" }
                .mapNotNull { segment ->
                    val kind = SkipKind.entries.firstOrNull { it.code == segment.text("category") } ?: return@mapNotNull null
                    val times = (segment["segment"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.doubleOrNull }
                    if (times.size == 2 && times[1] - times[0] >= 1) Skip(times[0], times[1], kind) else null
                }.sortedBy { it.from }
        }

        private fun JsonObject.text(key: String) = (this[key] as? JsonPrimitive)?.contentOrNull
    }
}
