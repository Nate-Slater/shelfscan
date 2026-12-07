package com.roaringbear.shelfscan.util

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * Tiny HTTP helper with no Android dependency. Hosts are all public, key-less
 * catalogue APIs. Failures collapse to null so callers can fall through to the
 * next provider instead of surfacing network noise to the user.
 */
class HttpClient(private val userAgent: String = DEFAULT_USER_AGENT) {

    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .callTimeout(25, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    suspend fun getText(url: String): String? = withContext(Dispatchers.IO) {
        runCatching {
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", userAgent)
                .header("Accept", "application/json")
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) null else response.body?.string()
            }
        }.getOrNull()
    }

    companion object {
        const val DEFAULT_USER_AGENT = "ShelfScan/1.0 (Android)"
    }
}
