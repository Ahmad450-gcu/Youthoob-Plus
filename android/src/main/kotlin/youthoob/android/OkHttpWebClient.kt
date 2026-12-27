package youthoob.android

import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import youthoob.core.net.WebClient
import youthoob.core.net.WebReply
import youthoob.core.net.WebRequest
import java.io.IOException
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit

/** Sends the shared code's requests on Android, which lacks Java's own web client. */
class OkHttpWebClient(shared: OkHttpClient, followRedirects: Boolean) : WebClient {
    private val http = shared.newBuilder().followRedirects(followRedirects).followSslRedirects(false).build()

    override fun send(request: WebRequest): WebReply = call(request).execute().use { reply(request, it) }

    override fun sendLater(request: WebRequest): CompletableFuture<WebReply> {
        val answer = CompletableFuture<WebReply>()
        call(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                answer.completeExceptionally(e)
            }

            override fun onResponse(call: Call, response: Response) {
                runCatching { response.use { reply(request, it) } }.fold(answer::complete, answer::completeExceptionally)
            }
        })
        return answer
    }

    private fun call(request: WebRequest): Call {
        val body = request.body?.toRequestBody() ?: if (request.method == "POST") ByteArray(0).toRequestBody() else null
        val builder = Request.Builder().url(request.url).method(request.method, body)
        request.headers.forEach { (name, value) -> builder.addHeader(name, value) }
        return http.newCall(builder.build()).apply { timeout().timeout(request.timeoutSeconds.toLong(), TimeUnit.SECONDS) }
    }

    private fun reply(request: WebRequest, response: Response) = WebReply(
        response.code, response.headers.toMultimap(), if (request.keepBody) response.body.bytes() else ByteArray(0), response.request.url.toString(),
    )
}
