package com.gpssimlab.domain

import org.json.JSONArray
import org.json.JSONObject

/** JSON encoding for points, paths and simulation targets (used by Room and for session restore). */
object SessionCodec {

    fun encodePoints(points: List<LatLng>): String {
        val arr = JSONArray()
        points.forEach { arr.put(JSONArray().put(it.latitude).put(it.longitude)) }
        return arr.toString()
    }

    fun decodePoints(json: String?): List<LatLng> {
        if (json.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(json)
            List(arr.length()) { i ->
                val p = arr.getJSONArray(i)
                LatLng(p.getDouble(0), p.getDouble(1))
            }
        }.getOrDefault(emptyList())
    }

    fun encodeTarget(target: SimulationTarget): String = JSONObject().apply {
        put("label", target.label)
        when (target) {
            is SimulationTarget.Point -> {
                put("type", "point")
                put("points", JSONArray(encodePoints(listOf(target.position))))
            }
            is SimulationTarget.Route -> {
                put("type", "route")
                put("points", JSONArray(encodePoints(target.path)))
            }
        }
    }.toString()

    fun decodeTarget(json: String?): SimulationTarget? {
        if (json.isNullOrBlank()) return null
        return runCatching {
            val obj = JSONObject(json)
            val points = decodePoints(obj.getJSONArray("points").toString())
            val label = obj.optString("label", "Restored session")
            when (obj.getString("type")) {
                "point" -> SimulationTarget.Point(points.first(), label)
                "route" -> if (points.size >= 2) SimulationTarget.Route(points, label) else null
                else -> null
            }
        }.getOrNull()
    }
}
