package io.github.zzeehhqo59.yt.engine.extractor_newpipe

import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import java.io.IOException
import java.io.ByteArrayOutputStream
import java.io.InputStream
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
        ProviderCancellation.register(call)
        try { return call.execute().use { response ->
            if (response.code == 429) throw RateLimitedException()
            Response(
                response.code, response.message, response.headers.toMultimap(),
                response.body?.let { readProviderText(it.byteStream(), charset = it.contentType()?.charset(Charsets.UTF_8) ?: Charsets.UTF_8) }.orEmpty(), response.request.url.toString()
            )
        } } finally { ProviderCancellation.clear(call) }
    }
}

/** Bound decompressed metadata as well as declared lengths. Media is transferred elsewhere. */
internal fun readProviderText(input: InputStream, limit: Int = 16 * 1024 * 1024,
                              charset: java.nio.charset.Charset = Charsets.UTF_8): String {
    require(limit > 0)
    val out = ByteArrayOutputStream(minOf(limit, 8192))
    val buffer = ByteArray(8192)
    while (true) {
        ProviderCancellation.checkActive()
        val n = input.read(buffer)
        if (n < 0) break
        if (n > limit - out.size()) throw IOException("Provider metadata exceeds limit")
        out.write(buffer, 0, n)
    }
    return out.toString(charset.name()).removePrefix("\uFEFF")
}
