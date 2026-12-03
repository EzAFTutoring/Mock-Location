package com.gpssimlab.data

import com.gpssimlab.data.db.RouteDao
import com.gpssimlab.data.db.RouteEntity
import com.gpssimlab.data.db.SavedLocationDao
import com.gpssimlab.data.db.SavedLocationEntity
import com.gpssimlab.domain.GeoMath
import com.gpssimlab.domain.LatLng
import com.gpssimlab.domain.MovementMode
import com.gpssimlab.domain.SavedLocation
import com.gpssimlab.domain.SavedRoute
import com.gpssimlab.domain.SessionCodec
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class SavedLocationRepository(private val dao: SavedLocationDao) {

    val locations: Flow<List<SavedLocation>> = dao.observeAll().map { list ->
        list.mapNotNull { e ->
            runCatching {
                SavedLocation(e.id, e.name, LatLng(e.latitude, e.longitude), e.note, e.createdAt)
            }.getOrNull()
        }
    }

    suspend fun save(name: String, position: LatLng, note: String? = null): Long =
        dao.insert(
            SavedLocationEntity(
                name = name.trim().ifBlank { position.format(5) },
                latitude = position.latitude,
                longitude = position.longitude,
                note = note,
            )
        )

    suspend fun rename(id: Long, name: String) = dao.rename(id, name.trim())
    suspend fun delete(id: Long) = dao.delete(id)
}

class RouteRepository(private val dao: RouteDao) {

    val routes: Flow<List<SavedRoute>> = dao.observeAll().map { list ->
        list.mapNotNull { e ->
            val waypoints = SessionCodec.decodePoints(e.waypointsJson)
            val path = SessionCodec.decodePoints(e.pathJson).ifEmpty { waypoints }
            if (path.size < 2) null else SavedRoute(
                id = e.id,
                name = e.name,
                waypoints = waypoints,
                path = path,
                mode = MovementMode.fromName(e.mode),
                distanceMeters = e.distanceMeters,
                createdAt = e.createdAt,
            )
        }
    }

    suspend fun save(name: String, waypoints: List<LatLng>, path: List<LatLng>, mode: MovementMode): Long {
        require(path.size >= 2) { "A route needs at least two points" }
        return dao.insert(
            RouteEntity(
                name = name.trim().ifBlank { "Route" },
                waypointsJson = SessionCodec.encodePoints(waypoints),
                pathJson = SessionCodec.encodePoints(path),
                mode = mode.name,
                distanceMeters = GeoMath.pathLength(path),
            )
        )
    }

    suspend fun rename(id: Long, name: String) = dao.rename(id, name.trim())
    suspend fun delete(id: Long) = dao.delete(id)
}
