package youthoob.core.tv

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import youthoob.core.Commenting
import youthoob.core.SecretStore
import youthoob.core.SignInException
import java.io.IOException
import java.net.URI
import java.net.URLEncoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.security.MessageDigest
import java.security.SecureRandom
import java.time.Duration
import java.util.Base64

/** Waits for the browser to come back from Google's page. */
fun interface BrowserReturn {
    /** Calls [open] with the address Google should return to. Returns what Google added to that address. */
    fun await(open: (returnAddress: String) -> Unit): Map<String, String>
}

/**
 * Publishes comments through Google's official service, with a key from the user's own Google project. The TV sign-in
 * cannot do this: YouTube answers 403, and its project has the official service switched off.
 */
class CommentAccount internal constructor(
    private val store: SecretStore, private val browser: BrowserReturn, private val service: CommentService, private val tokenAddress: String,
) : Commenting {
    constructor(store: SecretStore, browser: BrowserReturn) : this(store, browser, CommentService(), "https://oauth2.googleapis.com/token")

    private class Saved(val id: String, val secret: String, val refresh: String?, val name: String?)

    private val http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build()
    private var saved: Saved? = store.read()?.let { text ->
        runCatching { Json.parseToJsonElement(text).jsonObject }.getOrNull()?.let {
            Saved(it.text("id").orEmpty(), it.text("secret").orEmpty(), it.text("refresh"), it.text("name"))
        }
    }
    private var access: String? = null
    private var accessEnds = 0L

    override val hasKey: Boolean @Synchronized get() = saved != null
    override val ready: Boolean @Synchronized get() = saved?.refresh != null
    override val name: String? @Synchronized get() = saved?.name

    override fun useKey(fileText: String) {
        val file = runCatching { Json.parseToJsonElement(fileText).jsonObject }.getOrNull()
        val key = file?.get("installed") as? JsonObject
        val id = key?.text("client_id").orEmpty()
        val secret = key?.text("client_secret").orEmpty()
        if (file?.containsKey("web") == true) throw IOException("This key is for a website. Create one of the type \"Desktop app\".")
        if (!id.endsWith(".apps.googleusercontent.com") || secret.isEmpty()) {
            throw IOException("This is not a key file from Google. Its name usually starts with \"client_secret\".")
        }
        save(Saved(id, secret, null, null))
    }

    override fun connect(openBrowser: (String) -> Unit) {
        val key = synchronized(this) { saved } ?: throw IOException("Choose the key file first.")
        val proof = random()
        val state = random()
        val challenge = Base64.getUrlEncoder().withoutPadding().encodeToString(MessageDigest.getInstance("SHA-256").digest(proof.toByteArray()))
        var returnAddress = ""
        val answer = browser.await { address ->
            returnAddress = address
            openBrowser(
                "https://accounts.google.com/o/oauth2/v2/auth?" + form(
                    "client_id" to key.id, "redirect_uri" to address, "response_type" to "code", "scope" to SCOPE, "state" to state,
                    "code_challenge" to challenge, "code_challenge_method" to "S256", "access_type" to "offline", "prompt" to "consent select_account",
                ),
            )
        }
        if (answer["state"] != state) throw SignInException("The answer did not come from this sign-in. Try again.")
        val code = answer["code"] ?: throw SignInException("Google did not allow it (${answer["error"] ?: "no reason given"}).")
        val reply = token(key, "grant_type" to "authorization_code", "code" to code, "code_verifier" to proof, "redirect_uri" to returnAddress)
        val refresh = reply.text("refresh_token") ?: throw SignInException("Google sent an incomplete answer. Try again.")
        val name = service.channelName(synchronized(this) { access!! })
        save(Saved(key.id, key.secret, refresh, name))
    }

    override fun disconnect() = save(null)

    override fun post(videoId: String, text: String, replyTo: String?): String? = withToken { service.post(it, videoId, text, replyTo) }

    override fun createPlaylist(title: String, isPrivate: Boolean, videoId: String?) {
        val id = withToken { service.createPlaylist(it, title, isPrivate) }
        if (videoId != null) withToken { service.addToPlaylist(it, id, videoId) }
    }

    override fun deletePlaylist(playlistId: String) = withToken { service.deletePlaylist(it, playlistId) }

    private fun <T> withToken(request: (String) -> T): T = try {
        request(accessToken())
    } catch (e: CommentRefused) {
        // A key can end early. A refused request changed nothing, so sending it again is safe.
        if (e.status != 401) throw e
        synchronized(this) { access = null }
        request(accessToken())
    }

    @Synchronized
    private fun accessToken(): String {
        val key = saved
        val refresh = key?.refresh ?: throw SignInException("Set up commenting first.")
        access?.takeIf { System.currentTimeMillis() < accessEnds }?.let { return it }
        token(key, "grant_type" to "refresh_token", "refresh_token" to refresh)
        return access!!
    }

    @Synchronized
    private fun token(key: Saved, vararg fields: Pair<String, String>): JsonObject {
        val body = form("client_id" to key.id, "client_secret" to key.secret, *fields)
        val request = HttpRequest.newBuilder(URI.create(tokenAddress)).timeout(Duration.ofSeconds(20))
            .header("Content-Type", "application/x-www-form-urlencoded").POST(HttpRequest.BodyPublishers.ofString(body)).build()
        val reply = runCatching { Json.parseToJsonElement(http.send(request, HttpResponse.BodyHandlers.ofString()).body()).jsonObject }
            .getOrElse { throw IOException("Google could not be reached. Try again.", it) }
        when (val error = reply.text("error")) {
            null -> Unit
            "invalid_grant" -> {
                save(Saved(key.id, key.secret, null, null))
                throw SignInException("Google has ended the sign-in for comments. Connect again in Settings.")
            }
            else -> throw IOException("Google did not accept the key ($error).")
        }
        access = reply.text("access_token") ?: throw IOException("Google sent an incomplete answer.")
        accessEnds = System.currentTimeMillis() + ((reply.number("expires_in") ?: 3600) - 60) * 1000L
        return reply
    }

    @Synchronized
    private fun save(next: Saved?) {
        saved = next
        if (next?.refresh == null) access = null
        store.write(next?.let {
            buildJsonObject {
                put("id", it.id)
                put("secret", it.secret)
                it.refresh?.let { value -> put("refresh", value) }
                it.name?.let { value -> put("name", value) }
            }.toString()
        })
    }

    private fun random() = ByteArray(32).also(SecureRandom()::nextBytes).let { Base64.getUrlEncoder().withoutPadding().encodeToString(it) }

    private fun form(vararg fields: Pair<String, String>) = fields.joinToString("&") { (name, value) -> "$name=${URLEncoder.encode(value, Charsets.UTF_8)}" }

    private companion object {
        /** The only permission with which Google lets an app write comments. */
        const val SCOPE = "https://www.googleapis.com/auth/youtube.force-ssl"
    }
}
