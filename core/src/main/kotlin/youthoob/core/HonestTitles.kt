package youthoob.core

import java.io.IOException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import youthoob.core.net.Web
import youthoob.core.net.WebRequest

/** Titles that viewers wrote for the free DeArrow project, to replace those that promise too much. */
class HonestTitles(private val address: String = "https://sponsor.ajay.app") {
    private val http = Web.client()

    /** Null when nobody wrote one, or when the viewers prefer the original. */
    fun of(videoId: String): String? {
        val response = http.send(WebRequest("$address/api/branding/${fingerprint(videoId)}"))
        if (response.status == 404) return null
        if (response.status != 200) throw IOException("DeArrow: error ${response.status}")
        return parse(response.text, videoId)
    }

    internal companion object {
        fun parse(json: String, videoId: String): String? {
            val video = (Json.parseToJsonElement(json) as? JsonObject)?.get(videoId) as? JsonObject
            // The best one comes first. One with fewer than no votes was only suggested, and the viewers did not like it.
            val best = (video?.get("titles") as? JsonArray).orEmpty().filterIsInstance<JsonObject>().firstOrNull { it.flag("locked") || (it["votes"] as? JsonPrimitive)?.intOrNull.let { votes -> votes != null && votes >= 0 } }
            if (best == null || best.flag("original")) return null
            // A ">" protects the capital letters of the word behind it, for programs that change those.
            return (best["title"] as? JsonPrimitive)?.contentOrNull?.replace(Regex("(^|\\s)>(?=\\S)"), "$1")?.trim()?.ifEmpty { null }
        }

        private fun JsonObject.flag(key: String) = (this[key] as? JsonPrimitive)?.booleanOrNull == true
    }
}
