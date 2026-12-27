package youthoob.core.net

import java.util.concurrent.CompletableFuture
import java.util.zip.GZIPInputStream

/** One question to a website. */
class WebRequest(
    val url: String,
    val headers: List<Pair<String, String>> = emptyList(),
    val body: ByteArray? = null,
    val method: String = if (body == null) "GET" else "POST",
    val timeoutSeconds: Int = 10,
    /** False when only the status and headers matter. */
    val keepBody: Boolean = true,
)

class WebReply(
    val status: Int,
    /** The names are in lower case. */
    val headers: Map<String, List<String>>,
    val bytes: ByteArray,
    /** Where the answer came from in the end, after any redirects. */
    val url: String,
) {
    fun header(name: String): String? = headers[name.lowercase()]?.firstOrNull()

    val text: String by lazy {
        (if (header("Content-Encoding") == "gzip") GZIPInputStream(bytes.inputStream()).readBytes() else bytes).decodeToString()
    }
}

/** Sends requests. Problems with the connection come as an IOException, and slow answers as a SocketTimeoutException. */
interface WebClient {
    fun send(request: WebRequest): WebReply
    fun sendLater(request: WebRequest): CompletableFuture<WebReply>
}

/** Which program sends the requests. Java's own one does not exist on Android, so the app there sets another. */
object Web {
    @Volatile var create: (followRedirects: Boolean) -> WebClient = ::JavaWebClient

    fun client(followRedirects: Boolean = false): WebClient = create(followRedirects)
}
