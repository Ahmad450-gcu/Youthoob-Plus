package youthoob.core

import com.sun.net.httpserver.HttpServer
import java.io.File
import java.net.InetSocketAddress
import java.nio.ByteBuffer
import java.nio.file.Files
import kotlin.coroutines.cancellation.CancellationException
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DownloadTest {
    private val dir = Files.createTempDirectory("youthoob-test").toFile()
    private val files = mapOf("/v" to track(100, listOf(0, 200, 400), "V"), "/a" to track(1000, listOf(0, 3000), "A"))
    private var refusals = 0
    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
        createContext("/") { exchange ->
            val file = files.getValue(exchange.requestURI.path)
            val (from, to) = exchange.requestHeaders.getFirst("Range").removePrefix("bytes=").split('-').map { it.toInt() }
            if (refusals > 0) {
                refusals--
                exchange.sendResponseHeaders(403, -1)
            } else {
                exchange.sendResponseHeaders(206, (to - from + 1).toLong())
                exchange.responseBody.write(file, from, to - from + 1)
            }
            exchange.close()
        }
        start()
    }
    private var fresh = 0
    private val downloader = VideoDownloader(object : VideoLoader {
        override fun load(videoId: String) = VideoDetails(
            videoId, "", "", 0, false,
            video = listOf(VideoTrack(link("/v", "video"), 720, "avc1", hasAudio = false)),
            audio = listOf(AudioTrack(link("/a", "audio"), 128, "mp4a", null, isOriginal = true)), hlsUrl = null,
        )
        override fun startAfresh() { fresh++ }
    })

    private fun link(path: String, kind: String) = "http://127.0.0.1:${server.address.port}$path?mime=$kind%2Fmp4&clen=${files.getValue(path).size}"

    @AfterTest
    fun stop() {
        server.stop(0)
        dir.deleteRecursively()
    }

    @Test
    fun `joins picture and sound in order of time`() {
        val target = File(dir, "film.mp4")
        val progress = mutableListOf<Float>()
        assertEquals(720, downloader.download("id", 1080, target) { progress += it; true })
        assertEquals(1f, progress.last())
        val boxes = boxes(target.readBytes())
        assertEquals(listOf("ftyp", "moov", "moof", "mdat", "moof", "mdat", "moof", "mdat", "moof", "mdat", "moof", "mdat"), boxes.map { it.first })
        // Video pieces start at 0, 2, and 4 seconds, and audio pieces at 0 and 3.
        assertEquals(listOf("V0", "A0", "V200", "A3000", "V400"), boxes.filter { it.first == "mdat" }.map { it.second.decodeToString() })
        val moofs = boxes.filter { it.first == "moof" }.map { boxes(it.second) }
        assertEquals(listOf(1, 2, 3, 4, 5), moofs.map { int(it[0].second, 4) })
        assertEquals(listOf(1, 2, 1, 2, 1), moofs.map { int(boxes(it[1].second)[0].second, 4) })
        val moov = boxes(boxes[1].second)
        assertEquals(listOf("mvhd", "trak", "trak", "mvex"), moov.map { it.first })
        val sound = boxes(moov[2].second)[0].second
        assertEquals(2, int(sound, 12))
        assertEquals(600, int(sound, 20)) // 6 seconds in the units of the video file.
        assertEquals(listOf(1, 2), boxes(moov[3].second).map { int(it.second, 4) })
        assertEquals(listOf("film.mp4"), dir.list()!!.toList())
    }

    @Test
    fun `gets new links after a refusal, and saves sound alone`() {
        refusals = 1
        val target = File(dir, "song.m4a")
        assertEquals(0, downloader.download("id", 0, target) { true })
        assertEquals(1, fresh)
        assertContentEquals(files.getValue("/a"), target.readBytes())
    }

    @Test
    fun `a cancelled download leaves nothing behind`() {
        assertFailsWith<CancellationException> { downloader.download("id", 720, File(dir, "x.mp4")) { false } }
        assertTrue(dir.list()!!.isEmpty())
        assertFalse(File(dir, "x.mp4").exists())
    }

    @Test
    fun `tells sponsors, intros and reminders apart`() {
        fun part(kind: String, from: Int) = """{"category":"$kind","actionType":"skip","segment":[$from,${from + 5}]}"""
        val json = """[{"videoID":"mine","segments":[${part("interaction", 30)},${part("intro", 0)},${part("sponsor", 60)},${part("unknown", 90)}]}]"""
        assertEquals(listOf(Skip(0.0, 5.0, SkipKind.INTRO), Skip(30.0, 35.0, SkipKind.REMINDER), Skip(60.0, 65.0)), SponsorBlock.parse(json, "mine"))
    }

    @Test
    fun `an honest title is only used when viewers want it`() {
        fun title(text: String, votes: Int, more: String = "") = """{"title":"$text","votes":$votes,"original":false,"locked":false$more}"""
        fun best(vararg titles: String) = HonestTitles.parse("""{"other":{"titles":[${title("Wrong", 9)}]},"mine":{"titles":[${titles.joinToString()}]}}""", "mine")
        assertEquals("How an NVMe drive works", best(title("How an >NVMe drive works", 3)))
        assertEquals("Second", best(title("Unpopular", -1), title("Second", 0)))
        assertEquals(null, best())
        assertEquals(null, best("""{"title":"Same as before","votes":5,"original":true,"locked":false}""", title("Later", 1)))
        assertEquals(null, HonestTitles.parse("{}", "mine"))
    }

    @Test
    fun `reads only this video's sponsor times`() {
        val json = """[{"videoID":"other","segments":[{"category":"sponsor","actionType":"skip","segment":[1,20]}]},
            {"videoID":"mine","segments":[{"category":"sponsor","actionType":"skip","segment":[50,60.5]},
            {"category":"sponsor","actionType":"mute","segment":[5,9]},{"category":"sponsor","actionType":"skip","segment":[10,20]}]}]"""
        assertEquals(listOf(Skip(10.0, 20.0), Skip(50.0, 60.5)), SponsorBlock.parse(json, "mine"))
        assertEquals(emptyList(), SponsorBlock.parse(json, "unknown"))
    }

    private fun track(scale: Int, starts: List<Int>, name: String): ByteArray {
        val moov = box("moov", box("mvhd", ints(0, 0, 0, scale, scale * 6) + ByteArray(76) + ints(2)) +
            box("trak", box("tkhd", ints(0, 0, 0, 1, 0, scale * 6)) + box("mdia", box("mdhd", ints(0, 0, 0, scale, 0, 0)))) +
            box("mvex", box("trex", ints(0, 1, 1, 0, 0, 0))))
        val pieces = starts.fold(ByteArray(0)) { all, start ->
            all + box("moof", box("mfhd", ints(0, 9)) + box("traf", box("tfhd", ints(0x020000, 1)) + box("tfdt", ints(0, start)))) + box("mdat", "$name$start".toByteArray())
        }
        return box("ftyp", ByteArray(4)) + moov + box("sidx", ByteArray(8)) + pieces
    }

    private fun box(type: String, content: ByteArray) = ints(content.size + 8) + type.toByteArray() + content
    private fun ints(vararg values: Int) = ByteBuffer.allocate(values.size * 4).apply { values.forEach(::putInt) }.array()!!
    private fun int(bytes: ByteArray, at: Int) = ByteBuffer.wrap(bytes).getInt(at)
    private fun boxes(bytes: ByteArray): List<Pair<String, ByteArray>> {
        var at = 0
        return buildList {
            while (at < bytes.size) {
                val size = int(bytes, at)
                add(bytes.decodeToString(at + 4, at + 8) to bytes.copyOfRange(at + 8, at + size))
                at += size
            }
        }
    }
}
