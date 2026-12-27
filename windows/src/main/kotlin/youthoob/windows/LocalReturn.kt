package youthoob.windows

import com.sun.net.httpserver.HttpServer
import youthoob.core.SignInException
import youthoob.core.tv.BrowserReturn
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.URLDecoder
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

/** Lets the browser come back to this app after Google's page. It answers only this computer, and only while waiting. */
class LocalReturn : BrowserReturn {
    override fun await(open: (returnAddress: String) -> Unit): Map<String, String> {
        val answer = CompletableFuture<Map<String, String>>()
        val server = HttpServer.create(InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 0)
        server.createContext("/") { exchange ->
            val fields = exchange.requestURI.rawQuery.orEmpty().split('&').filter { '=' in it }
                .associate { it.substringBefore('=') to URLDecoder.decode(it.substringAfter('='), Charsets.UTF_8) }
            // Browsers also ask for a page icon.
            val expected = exchange.requestURI.path == "/" && ("code" in fields || "error" in fields)
            val page = (if (expected) "<!doctype html><title>Youthoob+</title><p style='font:18px sans-serif;margin:3em'>Done. You can close this page and go back to Youthoob+." else "").toByteArray()
            exchange.responseHeaders.add("Content-Type", "text/html; charset=utf-8")
            exchange.sendResponseHeaders(if (expected) 200 else 404, if (page.isEmpty()) -1 else page.size.toLong())
            exchange.responseBody.use { it.write(page) }
            if (expected) answer.complete(fields)
        }
        server.start()
        try {
            open("http://127.0.0.1:${server.address.port}/")
            return answer.get(5, TimeUnit.MINUTES)
        } catch (e: TimeoutException) {
            throw SignInException("Google's page was not finished in time. Try again.")
        } finally {
            server.stop(1)
        }
    }
}
