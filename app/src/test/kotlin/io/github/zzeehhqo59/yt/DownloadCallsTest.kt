package io.github.zzeehhqo59.yt

import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.Assert.*
import org.junit.Test

class DownloadCallsTest {
    @Test fun cancellationCoversActiveAndLateRegistration() {
        val client = OkHttpClient()
        val request = Request.Builder().url("https://example.invalid/").build()
        val tracker = DownloadCalls()
        val first = client.newCall(request)
        tracker.register(first)
        tracker.cancel()
        assertTrue(first.isCanceled())
        val late = client.newCall(request)
        tracker.register(late)
        assertTrue(late.isCanceled())
    }
}
