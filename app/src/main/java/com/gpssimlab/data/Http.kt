package com.gpssimlab.data

import com.gpssimlab.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Tiny HTTP GET helper. Keeps the dependency list short; both public APIs used here are plain JSON over GET. */
internal object Http {
    // OSM services require an identifying User-Agent (see their usage policies).
    private val userAgent = "GPSSimLab/${BuildConfig.VERSION_NAME} (Android research/testing app)"

    suspend fun get(url: String, timeoutMs: Int = 12_000): String = withContext(Dispatchers.IO) {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = timeoutMs
            readTimeout = timeoutMs
            requestMethod = "GET"
            setRequestProperty("User-Agent", userAgent)
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Accept-Language", java.util.Locale.getDefault().toLanguageTag())
        }
        try {
            val code = conn.responseCode
            if (code !in 200..299) throw IOException("HTTP $code from ${URL(url).host}")
            conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }
}
