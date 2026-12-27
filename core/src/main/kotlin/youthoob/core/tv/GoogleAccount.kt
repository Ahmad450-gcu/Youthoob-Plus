package youthoob.core.tv

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put
import youthoob.core.Account
import youthoob.core.SecretStore
import youthoob.core.SignInCode
import youthoob.core.SignInException
import java.io.IOException
import java.net.URI
import java.util.UUID

/** Signs in with a code, as a TV does. Keeps Google's long-lived key in [store]. */
class GoogleAccount(private val client: TvClient, private val store: SecretStore) : Account {
    private var refreshToken: String? = store.read()
    private var accessToken: String? = null
    private var accessTokenEnds = 0L

    override val signedIn: Boolean @Synchronized get() = refreshToken != null

    override fun requestCode(): SignInCode {
        if (client.page.clientId.isEmpty()) throw SignInException("YouTube has changed its sign-in, so this no longer works.")
        val reply = client.post("/o/oauth2/device/code", buildJsonObject {
            put("client_id", client.page.clientId)
            put("scope", "http://gdata.youtube.com https://www.googleapis.com/auth/youtube-paid-content")
            put("device_id", UUID.randomUUID().toString())
            put("device_model", "ytlr::")
        }).json
        val url = reply.text("verification_url")
        val host = url?.let { URI.create(it) }?.takeIf { it.scheme == "https" }?.host.orEmpty()
        // The user types their password there, so never open anything but Google.
        if (host !in TRUSTED_HOSTS) throw SignInException("Google did not give a sign-in code. Try again later.")
        return SignInCode(
            userCode = reply.text("user_code") ?: throw SignInException("Google did not give a sign-in code. Try again later."),
            pageUrl = url!!,
            secondsBetweenChecks = reply.number("interval") ?: 5,
            validSeconds = reply.number("expires_in") ?: 1800,
            deviceCode = reply.text("device_code").orEmpty(),
        )
    }

    override fun checkApproval(code: SignInCode): Boolean {
        val reply = token {
            put("code", code.deviceCode)
            put("grant_type", "http://oauth.net/grant_type/device/1.0")
        }
        return when (reply.text("error")) {
            null -> {
                save(reply)
                signedIn
            }
            "authorization_pending", "slow_down" -> false
            "access_denied" -> throw SignInException("The sign-in was declined on Google's page.")
            "expired_token" -> throw SignInException("The code has expired. Get a new one.")
            else -> throw SignInException("Google refused the sign-in (${reply.text("error")}).")
        }
    }

    @Synchronized
    override fun signOut() {
        val token = refreshToken
        refreshToken = null
        accessToken = null
        store.write(null)
        if (token != null) runCatching { client.post("/o/oauth2/revoke", buildJsonObject { put("token", token) }) }
    }

    /** A key for the next request, renewed when it is about to end. Null when signed out. */
    @Synchronized
    internal fun accessToken(renew: Boolean = false): String? {
        val refresh = refreshToken ?: return null
        if (renew || accessToken == null || System.currentTimeMillis() > accessTokenEnds) {
            val reply = token {
                put("refresh_token", refresh)
                put("grant_type", "refresh_token")
            }
            when (val error = reply.text("error")) {
                null -> save(reply)
                "invalid_grant" -> {
                    refreshToken = null
                    store.write(null)
                    throw SignInException("Your Google sign-in has ended. Please sign in again.")
                }
                else -> throw IOException("Google could not renew the sign-in ($error)")
            }
        }
        return accessToken
    }

    private fun token(fields: kotlinx.serialization.json.JsonObjectBuilder.() -> Unit) =
        client.post("/o/oauth2/token", buildJsonObject {
            put("client_id", client.page.clientId)
            put("client_secret", client.page.clientSecret)
            fields()
        }).json

    @Synchronized
    private fun save(reply: JsonObject) {
        accessToken = reply.text("access_token") ?: throw IOException("Google sent an incomplete answer")
        accessTokenEnds = System.currentTimeMillis() + ((reply.number("expires_in") ?: 3600) - 60) * 1000L
        reply.text("refresh_token")?.let {
            refreshToken = it
            store.write(it)
        }
    }

    private companion object {
        val TRUSTED_HOSTS = setOf("www.google.com", "google.com", "www.youtube.com", "youtube.com", "yt.be")
    }
}

/** Sends a request with the account's key, and once more with a new key when YouTube no longer accepts it. */
internal fun GoogleAccount.withToken(request: (token: String?) -> TvClient.Reply): TvClient.Reply {
    val reply = request(accessToken())
    return if (reply.status == 401 && signedIn) request(accessToken(renew = true)) else reply
}

internal fun JsonObject.text(key: String) = (this[key] as? JsonPrimitive)?.contentOrNull
internal fun JsonObject.number(key: String) = (this[key] as? JsonPrimitive)?.intOrNull
