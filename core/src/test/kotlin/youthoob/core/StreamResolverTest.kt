package youthoob.core

import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class StreamResolverTest {
    private var hlsStatus = 200
    private var master = MASTER
    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
        createContext("/") { exchange ->
            val path = exchange.requestURI.path
            val (status, body) = when {
                path.startsWith("/good") -> 206 to "ok"
                path.startsWith("/refused") -> 403 to ""
                path.startsWith("/far") -> 302.also { exchange.responseHeaders.add("Location", path.replace("/far", "/good")) } to ""
                path == "/live/master.m3u8" -> hlsStatus to master
                else -> 404 to ""
            }
            exchange.sendResponseHeaders(status, body.length.toLong().takeIf { it > 0 } ?: -1)
            exchange.responseBody.use { it.write(body.toByteArray()) }
        }
        start()
    }
    private val base = "http://127.0.0.1:${server.address.port}"

    @AfterTest
    fun stop() = server.stop(0)

    @Test
    fun `picks the best quality within the limit and the original audio`() {
        val stream = assertIs<PlayableStream.Direct>(resolver(video("good")).resolve("id", maxQuality = 1080))
        assertEquals(1080, stream.quality)
        assertContains(stream.videoUrl, "good-1080")
        assertContains(stream.audioUrl!!, "original")
    }

    @Test
    fun `finds the server that YouTube sends a video on to`() {
        val stream = assertIs<PlayableStream.Direct>(resolver(video("far")).start("id", 1080))
        assertContains(stream.videoUrl, "/good-1080")
    }

    @Test
    fun `uses the lowest quality when all are above the limit`() {
        assertEquals(720, resolver(video("good")).resolve("id", maxQuality = 144).quality)
    }

    @Test
    fun `switches to HLS when links are refused`() {
        val stream = assertIs<PlayableStream.Hls>(resolver(video("refused")).resolve("id", maxQuality = 720))
        assertEquals(720, stream.quality)
        assertContains(stream.playlist, "$base/live/720.m3u8")
        assertContains(stream.playlist, "URI=\"$base/live/audio-en.m3u8\"")
        assertFalse("1080.m3u8" in stream.playlist)
        assertFalse("audio-fr" in stream.playlist)
    }

    @Test
    fun `does not mistake a wide 1440p video for 1080p`() {
        val stream = assertIs<PlayableStream.Hls>(resolver(video("refused")).resolve("id", maxQuality = 1080))
        assertEquals(1080, stream.quality)
        assertContains(stream.playlist, "$base/live/1080.m3u8")
        assertEquals(1440, resolver(video("refused")).resolve("id", maxQuality = 2160).quality)
    }

    @Test
    fun `reloads the video when links are refused and HLS fails`() {
        hlsStatus = 500
        val stream = assertIs<PlayableStream.Direct>(resolver(video("refused"), video("good")).resolve("id"))
        assertContains(stream.videoUrl, "good")
    }

    @Test
    fun `starts at once with unchecked links and swaps them when they are refused`() {
        val resolver = resolver(video("refused"), video("good"))
        val first = assertIs<PlayableStream.Direct>(resolver.start("id"))
        assertContains(first.videoUrl, "refused")
        assertContains(assertIs<PlayableStream.Direct>(resolver.confirm(first, 1080)).videoUrl, "good")
        val good = resolver(video("good")).let { it to it.start("id") }
        assertSame(good.second, good.first.confirm(good.second, 1080))
    }

    @Test
    fun `warming up tries one new visitor and then leaves YouTube alone`() {
        assertContains(resolver(video("refused"), video("good")).warmUp("id")!!.videoUrl, "good")
        assertNull(resolver(video("refused"), video("refused"), video("good")).warmUp("id"))
    }

    @Test
    fun `fails when reloading does not help`() {
        hlsStatus = 500
        assertFails { resolver(video("refused"), video("refused")).resolve("id") }
    }

    @Test
    fun `always uses HLS for livestreams`() {
        assertIs<PlayableStream.Hls>(resolver(video("good").copy(isLive = true)).resolve("id"))
    }

    @Test
    fun `plays the original language until the user picks another`() {
        val resolver = resolver(video("good"))
        val stream = assertIs<PlayableStream.Direct>(resolver.resolve("id"))
        assertEquals("$base/original", stream.audioUrl)
        assertEquals(listOf("English", "French"), stream.details.languages.map { it.title })
        val dubbed = assertIs<PlayableStream.Direct>(resolver.select(stream.details.copy(spoken = "French"), 1080))
        assertEquals("$base/dubbed", dubbed.audioUrl)
        assertEquals("$base/dubbed", assertIs<PlayableStream.Direct>(resolver.select(dubbed.details, 720)).audioUrl)
    }

    @Test
    fun `a playlist plays the original too, even when a dubbed language is the default`() {
        val live = video("good").copy(isLive = true)
        master = MASTER.replace("NAME=\"fr\",DEFAULT=NO", "NAME=\"Hindi original\",LANGUAGE=\"hi\",DEFAULT=NO")
        val stream = assertIs<PlayableStream.Hls>(resolver(live).resolve("id"))
        assertTrue("audio-fr" in stream.playlist && "audio-en" !in stream.playlist, stream.playlist)
        assertEquals("hi", stream.language)
        assertEquals(listOf("Hindi original", "en"), stream.details.languages.map { it.title })
        assertEquals("Hindi original", stream.details.language)
        val english = assertIs<PlayableStream.Hls>(resolver(live).select(stream.details.copy(spoken = "en"), 1080))
        assertTrue("audio-en" in english.playlist && "audio-fr" !in english.playlist, english.playlist)
        assertEquals("en", english.details.language)
        assertTrue("audio-en" in assertIs<PlayableStream.Hls>(resolver(live.copy(spoken = "en")).resolve("id")).playlist)
    }

    private fun resolver(vararg loads: VideoDetails): StreamResolver {
        val remaining = loads.toMutableList()
        return StreamResolver { remaining.removeFirst() }
    }

    private fun video(kind: String) = VideoDetails(
        id = "id", title = "", channel = "", durationSeconds = 60, isLive = false,
        video = listOf(2160, 1080, 720).map { VideoTrack("$base/$kind-$it?clen=1000", it, "avc1", hasAudio = false) },
        audio = listOf(
            AudioTrack("$base/dubbed", 160, "opus", "fr", isOriginal = false),
            AudioTrack("$base/original", 128, "opus", "en", isOriginal = true),
        ),
        hlsUrl = "$base/live/master.m3u8",
    )

    private companion object {
        val MASTER = """
            #EXTM3U
            #EXT-X-MEDIA:URI="audio-fr.m3u8",TYPE=AUDIO,GROUP-ID="234",NAME="fr",DEFAULT=NO
            #EXT-X-MEDIA:URI="audio-en.m3u8",TYPE=AUDIO,GROUP-ID="234",NAME="en",DEFAULT=YES
            #EXT-X-STREAM-INF:BANDWIDTH=2000,RESOLUTION=1280x720,AUDIO="234"
            720.m3u8
            #EXT-X-STREAM-INF:BANDWIDTH=4000,RESOLUTION=1920x1080,AUDIO="234"
            1080.m3u8
            #EXT-X-STREAM-INF:BANDWIDTH=7000,RESOLUTION=2560x1078,AUDIO="234"
            wide-1440.m3u8
        """.trimIndent()
    }
}
