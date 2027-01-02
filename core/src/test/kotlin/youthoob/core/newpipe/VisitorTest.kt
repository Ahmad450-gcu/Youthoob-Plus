package youthoob.core.newpipe

import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import org.schabi.newpipe.extractor.downloader.Request

class VisitorTest {
    private var asked = 0
    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
        createContext("/") { exchange ->
            val body = "visitor ${++asked}".toByteArray()
            exchange.sendResponseHeaders(200, body.size.toLong())
            exchange.responseBody.use { it.write(body) }
        }
        start()
    }
    private val file = Files.createTempDirectory("visitor").resolve("visitor.json").toFile()

    private fun HttpDownloader.visitor() = execute(
        Request.newBuilder().post("http://127.0.0.1:${server.address.port}/youtubei/v1/visitor_id", """{"clientName":"WEB"}""".toByteArray()).build(),
    ).responseBody()

    @AfterTest
    fun stop() = server.stop(0)

    @Test
    fun `a visitor that works stays the same after a restart`() {
        val first = HttpDownloader(file)
        assertEquals("visitor 1", first.visitor())
        // Not before a video has worked with it.
        assertFalse(file.exists())
        first.keepVisitor()
        assertEquals("visitor 1", HttpDownloader(file).visitor())
    }

    @Test
    fun `a refused visitor is not brought back by a restart`() {
        val first = HttpDownloader(file).apply { visitor(); keepVisitor(); forgetKept() }
        assertEquals("visitor 1", first.visitor())
        assertEquals("visitor 2", HttpDownloader(file).visitor())
    }
}
