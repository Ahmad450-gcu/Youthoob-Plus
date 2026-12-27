package youthoob.core.tv

import com.sun.net.httpserver.HttpServer
import youthoob.core.SecretStore
import youthoob.core.SignInException
import java.io.IOException
import java.net.InetSocketAddress
import java.net.URI
import java.net.URLDecoder
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CommentAccountTest {
    private class Memory : SecretStore {
        var text: String? = null
        override fun read() = text
        override fun write(secret: String?) { text = secret }
    }

    private val requests = mutableListOf<Triple<String, String, String?>>()
    private var tokenReply = """{"access_token":"A1","refresh_token":"R1","expires_in":3600}"""
    private var postStatus = ArrayDeque<Pair<Int, String>>()
    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
        createContext("/") { exchange ->
            val body = exchange.requestBody.readBytes().decodeToString()
            requests += Triple(exchange.requestURI.toString(), body, exchange.requestHeaders.getFirst("Authorization"))
            val (status, reply) = when {
                exchange.requestURI.path == "/token" -> 200 to tokenReply
                exchange.requestURI.path == "/api/channels" -> 200 to """{"items":[{"snippet":{"title":"My channel"}}]}"""
                else -> postStatus.removeFirstOrNull() ?: (200 to """{"id":"new1"}""")
            }
            exchange.sendResponseHeaders(status, 0)
            exchange.responseBody.use { it.write(reply.toByteArray()) }
        }
        start()
    }
    private val base = "http://127.0.0.1:${server.address.port}"
    private val store = Memory()
    private var opened = ""
    private var wrongState = false

    private fun query(address: String) = URI(address).rawQuery.split('&').associate { it.substringBefore('=') to URLDecoder.decode(it.substringAfter('='), Charsets.UTF_8) }
    private val browser = BrowserReturn { open ->
        open("http://127.0.0.1:9/")
        mapOf("code" to "C1", "state" to if (wrongState) "other" else query(opened).getValue("state"))
    }
    private fun account() = CommentAccount(store, browser, CommentService("$base/api"), "$base/token")
    private val keyFile = """{"installed":{"client_id":"me.apps.googleusercontent.com","client_secret":"S"}}"""

    @AfterTest
    fun stop() = server.stop(0)

    @Test
    fun `connects, remembers it, and posts comments and replies`() {
        val account = account()
        account.useKey(keyFile)
        assertFalse(account.ready)
        account.connect { opened = it }
        assertTrue(opened.startsWith("https://accounts.google.com/"))
        assertEquals("https://www.googleapis.com/auth/youtube.force-ssl", query(opened)["scope"])
        assertEquals("My channel", account.name)

        val later = account()
        assertTrue(later.ready)
        assertEquals("new1", later.post("dQw4w9WgXcQ", "Hello \"you\""))
        later.post("dQw4w9WgXcQ", "Reply", "Ug1")
        val sent = requests.takeLast(2)
        assertEquals(listOf("/api/commentThreads?part=snippet", "/api/comments?part=snippet"), sent.map { it.first })
        assertContains(sent[0].second, "\"videoId\":\"dQw4w9WgXcQ\"")
        assertContains(sent[0].second, "\"textOriginal\":\"Hello \\\"you\\\"\"")
        assertContains(sent[1].second, "\"parentId\":\"Ug1\"")
        assertTrue(sent.all { it.third == "Bearer A1" })
        later.disconnect()
        assertFalse(account().hasKey)
    }

    @Test
    fun `refuses wrong files and answers from elsewhere`() {
        val account = account()
        assertFailsWith<IOException> { account.useKey("hello") }
        assertContains(assertFailsWith<IOException> { account.useKey("""{"web":{"client_id":"x"}}""") }.message!!, "Desktop app")
        account.useKey(keyFile)
        wrongState = true
        assertFailsWith<SignInException> { account.connect { opened = it } }
        assertFalse(account.ready)
        assertTrue(requests.isEmpty())
    }

    @Test
    fun `creates a private playlist with a video in it, and deletes it`() {
        val account = account().apply { useKey(keyFile); connect { opened = it } }
        account.createPlaylist("Trips", isPrivate = true, "dQw4w9WgXcQ")
        account.deletePlaylist("PL1")
        val sent = requests.takeLast(3)
        assertEquals(listOf("/api/playlists?part=snippet,status", "/api/playlistItems?part=snippet", "/api/playlists?id=PL1"), sent.map { it.first })
        assertContains(sent[0].second, "\"privacyStatus\":\"private\"")
        assertContains(sent[1].second, "\"playlistId\":\"new1\"")
    }

    @Test
    fun `renews an ended key once, and explains refusals`() {
        val account = account().apply { useKey(keyFile); connect { opened = it } }
        postStatus += 401 to "{}"
        assertEquals("new1", account.post("dQw4w9WgXcQ", "Hi"))
        postStatus += 403 to """{"error":{"message":"No <b>way</b>","errors":[{"reason":"commentsDisabled"}]}}"""
        assertContains(assertFailsWith<IOException> { account.post("dQw4w9WgXcQ", "Hi") }.message!!, "turned off for this video")
        postStatus += 401 to "{}"
        tokenReply = """{"error":"invalid_grant"}"""
        assertFailsWith<SignInException> { account.post("dQw4w9WgXcQ", "Hi") }
        assertFalse(account.ready)
        assertTrue(account.hasKey)
    }
}
