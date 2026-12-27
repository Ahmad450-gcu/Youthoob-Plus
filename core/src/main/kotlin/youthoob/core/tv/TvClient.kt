package youthoob.core.tv

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import java.io.File
import java.io.IOException
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import java.util.zip.GZIPInputStream

/** What YouTube's TV page says about itself. Read fresh on each run, because YouTube changes it. */
internal class TvPage(val version: String, val country: String, val clientId: String, val clientSecret: String, val playerPath: String?)

/** Sends requests the way YouTube's TV website does. The TV version is the only one that accepts a sign-in by code. */
class TvClient internal constructor(private val base: String, private val playerVersionFile: File?) {
    /** [playerVersionFile] saves downloading YouTube's large player script on every run. */
    constructor(playerVersionFile: File) : this("https://www.youtube.com", playerVersionFile)

    private val http = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(10))
        .followRedirects(HttpClient.Redirect.NORMAL)
        .build()

    internal val page: TvPage by lazy {
        val html = send(request("/tv").GET().build()).body().replace("\n", "")
        fun find(pattern: String) = Regex(pattern).find(html)?.groupValues?.drop(1)
        val (id, secret) = find("clientId:\"([^\"]+)\",\\w+:\"([^\"]+)\"") ?: listOf("", "")
        TvPage(
            version = find("\"INNERTUBE_CLIENT_VERSION\":\"([^\"]+)\"")?.first() ?: throw IOException("YouTube's TV page has changed"),
            country = find("\"(?:INNERTUBE_CONTEXT_GL|GL)\":\"([A-Z]{2})\"")?.first() ?: "US",
            clientId = id,
            clientSecret = secret,
            // The "tcl" edition has the longer version number that signed-in TV requests need.
            playerPath = find("\"jsUrl\":\"(/s/player/[^/\"]+/)")?.first()
                ?.let { it + "tv-player-ias-tcl.vflset/tv-player-ias-tcl.js" },
        )
    }

    /** YouTube only accepts a player request that names the version of its current player script. */
    private val playerVersion: Int? by lazy {
        val path = page.playerPath ?: return@lazy null
        val saved = runCatching { playerVersionFile?.readText()?.split(' ') }.getOrNull()
        if (saved?.size == 2 && saved[0] == path) return@lazy saved[1].toIntOrNull()
        val script = send(request(path).GET().build()).body()
        val version = Regex("signatureTimestamp[:=]\"?(\\d{8})").find(script)?.groupValues?.get(1)?.toInt()
        if (version != null) runCatching { playerVersionFile?.writeText("$path $version") }
        version
    }

    internal class Reply(val status: Int, val json: JsonObject)

    /** [token] is sent only to YouTube, and only when given. */
    internal fun browse(token: String?, content: Pair<String, String>) = send("browse", token) { put(content.first, content.second) }

    internal fun player(token: String?, videoId: String) = send("player", token) {
        put("videoId", videoId)
        putJsonObject("playbackContext") {
            putJsonObject("contentPlaybackContext") { put("signatureTimestamp", playerVersion) }
        }
    }

    /** Opens a [link] that came from YouTube. The token never goes to any other site. */
    internal fun ping(token: String?, link: String): Reply {
        val uri = URI.create(link)
        val trusted = uri.scheme == "https" && uri.host.orEmpty().endsWith(".youtube.com") || link.startsWith("$base/")
        if (!trusted) throw IOException("Not a YouTube link")
        val request = request(uri).GET()
        token?.let { request.header("Authorization", "Bearer $it") }
        return Reply(send(request.build()).statusCode(), JsonObject(emptyMap()))
    }

    /** Asks YouTube for [what], with [content] added to what every request needs. */
    internal fun send(what: String, token: String?, content: JsonObjectBuilder.() -> Unit): Reply {
        val body = buildJsonObject {
            putJsonObject("context") {
                putJsonObject("client") {
                    put("clientName", "TVHTML5")
                    put("clientVersion", page.version)
                    put("hl", "en")
                    put("gl", page.country)
                }
            }
            content()
        }
        return post("/youtubei/v1/$what", body, token)
    }

    internal fun post(path: String, body: JsonElement, token: String? = null): Reply {
        val request = request(path)
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(body.toString()))
        token?.let { request.header("Authorization", "Bearer $it") }
        val response = send(request.build())
        val json = runCatching { Json.parseToJsonElement(response.body()).jsonObject }.getOrDefault(JsonObject(emptyMap()))
        return Reply(response.statusCode(), json)
    }

    private fun request(path: String) = request(URI.create(base + path))

    private fun request(uri: URI) = HttpRequest.newBuilder(uri)
        .timeout(Duration.ofSeconds(20))
        .header("User-Agent", "Mozilla/5.0 (ChromiumStylePlatform) Cobalt/Version")
        .header("Accept-Encoding", "gzip")

    private class Answer(private val status: Int, private val text: String) {
        fun statusCode() = status
        fun body() = text
    }

    private fun send(request: HttpRequest): Answer {
        val response = http.send(request, HttpResponse.BodyHandlers.ofByteArray())
        val isGzip = response.headers().firstValue("Content-Encoding").orElse("") == "gzip"
        val bytes = if (isGzip) GZIPInputStream(response.body().inputStream()).readBytes() else response.body()
        return Answer(response.statusCode(), bytes.decodeToString())
    }
}
