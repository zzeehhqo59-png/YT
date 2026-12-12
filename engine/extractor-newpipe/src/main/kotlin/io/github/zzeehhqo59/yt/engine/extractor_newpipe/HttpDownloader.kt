package io.github.zzeehhqo59.yt.engine.extractor_newpipe

import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import java.io.IOException
import java.util.concurrent.TimeUnit

internal class RateLimitedException : IOException("Provider rate limit")

/** No persistent cookies, authentication, body logging or automatic retry of rate limits. */
internal class HttpDownloader : Downloader() {
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .callTimeout(35, TimeUnit.SECONDS)
        .followSslRedirects(false)
        .build()

    override fun execute(request: Request): Response {
        val builder = okhttp3.Request.Builder().url(request.url())
        request.headers().forEach { (name, values) ->
            values.forEach { value -> builder.addHeader(name, value) }
        }
        val method = request.httpMethod()
        val body = request.dataToSend()?.toRequestBody()
            ?: if (method == "POST" || method == "PUT" || method == "PATCH") ByteArray(0).toRequestBody() else null
        val call = client.newCall(builder.method(method, body).build())
        return call.execute().use { response ->
            if (response.code == 429) throw RateLimitedException()
            Response(
                response.code, response.message, response.headers.toMultimap(),
                response.body?.string().orEmpty(), response.request.url.toString()
            )
        }
    }
}
