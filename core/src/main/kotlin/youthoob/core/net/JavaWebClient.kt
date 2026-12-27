package youthoob.core.net

import java.net.SocketTimeoutException
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.net.http.HttpTimeoutException
import java.time.Duration
import java.util.concurrent.CompletableFuture

/** Java's own web client. Used everywhere except on Android. */
internal class JavaWebClient(followRedirects: Boolean) : WebClient {
    private val http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10))
        .followRedirects(if (followRedirects) HttpClient.Redirect.NORMAL else HttpClient.Redirect.NEVER).build()

    override fun send(request: WebRequest): WebReply = try {
        if (request.keepBody) http.send(request.toJava(), HttpResponse.BodyHandlers.ofByteArray()).let { reply(it, it.body()) }
        else reply(http.send(request.toJava(), HttpResponse.BodyHandlers.discarding()), NOTHING)
    } catch (e: HttpTimeoutException) {
        throw SocketTimeoutException(e.message).apply { initCause(e) }
    }

    override fun sendLater(request: WebRequest): CompletableFuture<WebReply> =
        if (request.keepBody) http.sendAsync(request.toJava(), HttpResponse.BodyHandlers.ofByteArray()).thenApply { reply(it, it.body()) }
        else http.sendAsync(request.toJava(), HttpResponse.BodyHandlers.discarding()).thenApply { reply(it, NOTHING) }

    private fun reply(response: HttpResponse<*>, body: ByteArray) =
        WebReply(response.statusCode(), response.headers().map().mapKeys { it.key.lowercase() }, body, response.uri().toString())

    private fun WebRequest.toJava(): HttpRequest {
        val content = body?.let(HttpRequest.BodyPublishers::ofByteArray) ?: HttpRequest.BodyPublishers.noBody()
        val builder = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(timeoutSeconds.toLong())).method(method, content)
        headers.forEach { (name, value) -> builder.header(name, value) }
        return builder.build()
    }

    private companion object {
        val NOTHING = ByteArray(0)
    }
}
