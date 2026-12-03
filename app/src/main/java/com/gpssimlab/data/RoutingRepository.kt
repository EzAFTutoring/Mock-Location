package com.gpssimlab.data

import com.gpssimlab.domain.LatLng
import com.gpssimlab.domain.MovementMode
import org.json.JSONObject
import java.util.Locale

/**
 * Optional "snap to roads" using the public OSRM instances run by the OpenStreetMap Germany
 * community (routing.openstreetmap.de), which offer separate car, bike and foot profiles.
 * These are free, rate-limited demo servers: fine for personal testing, not for heavy use.
 * If routing fails the app keeps the straight-line route.
 */
class RoutingRepository {

    suspend fun route(waypoints: List<LatLng>, mode: MovementMode): Result<List<LatLng>> = runCatching {
        require(waypoints.size >= 2) { "Add at least two waypoints" }
        require(waypoints.size <= 25) { "Road snapping supports up to 25 waypoints" }
        val profile = when (mode) {
            MovementMode.WALKING -> "routed-foot"
            MovementMode.CYCLING -> "routed-bike"
            MovementMode.DRIVING -> "routed-car"
        }
        val coords = waypoints.joinToString(";") {
            String.format(Locale.US, "%.6f,%.6f", it.longitude, it.latitude)
        }
        val url = "https://routing.openstreetmap.de/$profile/route/v1/driving/$coords?overview=full&geometries=geojson"
        val root = JSONObject(Http.get(url, timeoutMs = 20_000))
        if (root.optString("code") != "Ok") {
            throw IllegalStateException("Routing failed: ${root.optString("message", root.optString("code"))}")
        }
        val coordinates = root.getJSONArray("routes").getJSONObject(0)
            .getJSONObject("geometry").getJSONArray("coordinates")
        val path = List(coordinates.length()) { i ->
            val c = coordinates.getJSONArray(i)
            LatLng(c.getDouble(1), c.getDouble(0))
        }
        if (path.size < 2) throw IllegalStateException("Routing returned an empty path")
        path
    }
}
