package com.gpssimlab.data

import android.content.Context
import android.location.Address
import android.location.Geocoder
import android.os.Build
import com.gpssimlab.domain.LatLng
import com.gpssimlab.domain.SearchResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.Locale
import kotlin.coroutines.resume

/**
 * Search strategy:
 *  1. If the query is a coordinate pair ("43.26, -79.92"), use it directly. No network needed.
 *  2. Android's platform Geocoder (backed by Google on GMS devices; may be absent elsewhere).
 *  3. OpenStreetMap Nominatim as a fallback (no API key; light usage only, per its policy).
 */
class GeocodingRepository(private val context: Context) {

    suspend fun search(query: String): Result<List<SearchResult>> = runCatching {
        val q = query.trim()
        require(q.isNotEmpty()) { "Type a place, address or coordinates" }

        parseCoordinates(q)?.let { return@runCatching listOf(SearchResult("Coordinates", it.format(6), it, isCoordinate = true)) }

        val platform = runCatching { platformSearch(q) }.getOrDefault(emptyList())
        if (platform.isNotEmpty()) return@runCatching platform

        val osm = nominatimSearch(q)
        if (osm.isEmpty()) throw NoSuchElementException("No results for \"$q\"")
        osm
    }

    suspend fun reverse(position: LatLng): String? {
        val platform = runCatching { platformReverse(position) }.getOrNull()
        if (!platform.isNullOrBlank()) return platform
        return runCatching { nominatimReverse(position) }.getOrNull()
    }

    // ---------- Coordinates ----------

    companion object {
        private val COORD_REGEX = Regex("""^\s*(-?\d{1,3}(?:\.\d+)?)\s*[,;\s]\s*(-?\d{1,3}(?:\.\d+)?)\s*$""")

        fun parseCoordinates(text: String): LatLng? {
            val m = COORD_REGEX.matchEntire(text) ?: return null
            val lat = m.groupValues[1].toDoubleOrNull() ?: return null
            val lng = m.groupValues[2].toDoubleOrNull() ?: return null
            if (lat !in -90.0..90.0 || lng !in -180.0..180.0) return null
            return LatLng(lat, lng)
        }
    }

    // ---------- Platform Geocoder ----------

    private suspend fun platformSearch(q: String): List<SearchResult> {
        if (!Geocoder.isPresent()) return emptyList()
        val geocoder = Geocoder(context, Locale.getDefault())
        val addresses: List<Address> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            withTimeoutOrNull(8_000) {
                suspendCancellableCoroutine { cont ->
                    geocoder.getFromLocationName(q, 8, object : Geocoder.GeocodeListener {
                        override fun onGeocode(addresses: MutableList<Address>) {
                            if (cont.isActive) cont.resume(addresses)
                        }

                        override fun onError(errorMessage: String?) {
                            if (cont.isActive) cont.resume(emptyList())
                        }
                    })
                }
            } ?: emptyList()
        } else {
            withContext(Dispatchers.IO) {
                @Suppress("DEPRECATION")
                geocoder.getFromLocationName(q, 8) ?: emptyList()
            }
        }
        return addresses.filter { it.hasLatitude() && it.hasLongitude() }.map { a ->
            val line = a.getAddressLine(0)
            SearchResult(
                title = a.featureName?.takeIf { it.isNotBlank() && it != a.subThoroughfare } ?: line ?: q,
                subtitle = line,
                position = LatLng(a.latitude, a.longitude),
            )
        }
    }

    private suspend fun platformReverse(p: LatLng): String? {
        if (!Geocoder.isPresent()) return null
        val geocoder = Geocoder(context, Locale.getDefault())
        val list: List<Address> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            withTimeoutOrNull(6_000) {
                suspendCancellableCoroutine { cont ->
                    geocoder.getFromLocation(p.latitude, p.longitude, 1, object : Geocoder.GeocodeListener {
                        override fun onGeocode(addresses: MutableList<Address>) {
                            if (cont.isActive) cont.resume(addresses)
                        }

                        override fun onError(errorMessage: String?) {
                            if (cont.isActive) cont.resume(emptyList())
                        }
                    })
                }
            } ?: emptyList()
        } else {
            withContext(Dispatchers.IO) {
                @Suppress("DEPRECATION")
                geocoder.getFromLocation(p.latitude, p.longitude, 1) ?: emptyList()
            }
        }
        return list.firstOrNull()?.getAddressLine(0)
    }

    // ---------- Nominatim ----------

    private suspend fun nominatimSearch(q: String): List<SearchResult> {
        val url = "https://nominatim.openstreetmap.org/search?format=jsonv2&limit=8&q=" +
            URLEncoder.encode(q, "UTF-8")
        val arr = JSONArray(Http.get(url))
        return List(arr.length()) { i -> arr.getJSONObject(i) }.mapNotNull { o ->
            val lat = o.optString("lat").toDoubleOrNull() ?: return@mapNotNull null
            val lon = o.optString("lon").toDoubleOrNull() ?: return@mapNotNull null
            val display = o.optString("display_name")
            SearchResult(
                title = o.optString("name").ifBlank { display.substringBefore(",") },
                subtitle = display,
                position = LatLng(lat, lon),
            )
        }
    }

    private suspend fun nominatimReverse(p: LatLng): String? {
        val url = "https://nominatim.openstreetmap.org/reverse?format=jsonv2&zoom=18&lat=${p.latitude}&lon=${p.longitude}"
        return JSONObject(Http.get(url)).optString("display_name").takeIf { it.isNotBlank() }
    }
}
