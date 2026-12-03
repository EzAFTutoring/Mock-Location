package com.gpssimlab.ui.map

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.gpssimlab.R
import com.gpssimlab.domain.GeoMath
import com.gpssimlab.domain.LatLng
import com.gpssimlab.ui.theme.LocalIsDarkTheme
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline
import org.osmdroid.views.overlay.TilesOverlay
import kotlin.math.roundToInt

/**
 * Compose wrapper around an osmdroid [MapView] (OpenStreetMap tiles, no API key).
 * The MapView is tied to the screen's lifecycle and detached when it leaves composition, so it does not leak.
 */
@Composable
fun OsmMap(
    modifier: Modifier,
    initialCenter: LatLng,
    initialZoom: Double,
    selected: LatLng?,
    waypoints: List<LatLng>,
    path: List<LatLng>,
    editingRoute: Boolean,
    simPosition: LatLng?,
    simBearing: Float,
    followSimulation: Boolean,
    camera: CameraRequest?,
    onCameraConsumed: () -> Unit,
    onTap: (LatLng) -> Unit,
    onViewportSaved: (LatLng, Double) -> Unit,
) {
    val context = LocalContext.current
    val dark = LocalIsDarkTheme.current
    val routeColor = MaterialTheme.colorScheme.primary.toArgb()
    val currentOnTap by rememberUpdatedState(onTap)
    val currentOnViewportSaved by rememberUpdatedState(onViewportSaved)

    val mapView = remember {
        MapView(context).apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
            isTilesScaledToDpi = true
            setMinZoomLevel(3.0)
            setMaxZoomLevel(20.0)
            isVerticalMapRepetitionEnabled = false
            setScrollableAreaLimitLatitude(MapView.getTileSystem().maxLatitude, MapView.getTileSystem().minLatitude, 0)
            controller.setZoom(initialZoom)
            controller.setCenter(GeoPoint(initialCenter.latitude, initialCenter.longitude))
        }
    }
    val overlays = remember { MapOverlays(context, mapView) }

    // Tap handling sits underneath the other overlays.
    DisposableEffect(mapView) {
        val events = MapEventsOverlay(object : MapEventsReceiver {
            override fun singleTapConfirmedHelper(p: GeoPoint): Boolean {
                val lat = p.latitude.coerceIn(-85.0, 85.0)
                currentOnTap(LatLng(lat, GeoMath.normalizeLongitude(p.longitude)))
                return true
            }

            override fun longPressHelper(p: GeoPoint): Boolean = false
        })
        mapView.overlays.add(0, events)
        onDispose { mapView.overlays.remove(events) }
    }

    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle, mapView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) mapView.onResume()
        onDispose {
            lifecycle.removeObserver(observer)
            val c = mapView.mapCenter
            currentOnViewportSaved(
                LatLng(c.latitude.coerceIn(-85.0, 85.0), GeoMath.normalizeLongitude(c.longitude)),
                mapView.zoomLevelDouble,
            )
            mapView.onPause()
            mapView.onDetach()
        }
    }

    LaunchedEffect(camera) {
        val req = camera ?: return@LaunchedEffect
        val bounds = req.bounds
        if (bounds != null && bounds.size >= 2) {
            val box = BoundingBox.fromGeoPointsSafe(bounds.map { GeoPoint(it.latitude, it.longitude) })
                .increaseByScale(1.25f)
            if (mapView.width > 0 && mapView.height > 0) {
                mapView.zoomToBoundingBox(box, true, 120)
            } else {
                mapView.addOnFirstLayoutListener { _, _, _, _, _ -> mapView.zoomToBoundingBox(box, false, 120) }
            }
        } else if (req.target != null) {
            val point = GeoPoint(req.target.latitude, req.target.longitude)
            mapView.controller.animateTo(point, req.zoom ?: mapView.zoomLevelDouble, 600L)
        }
        onCameraConsumed()
    }

    AndroidView(
        modifier = modifier,
        factory = { mapView },
        update = { map ->
            map.overlayManager.tilesOverlay.setColorFilter(if (dark) TilesOverlay.INVERT_COLORS else null)
            overlays.sync(selected, waypoints, path, editingRoute, simPosition, simBearing, routeColor)
            if (followSimulation && simPosition != null) {
                map.controller.animateTo(GeoPoint(simPosition.latitude, simPosition.longitude))
            }
        },
    )
}

/** Owns the overlay objects so they are reused across recompositions instead of re-created. */
private class MapOverlays(context: Context, private val map: MapView) {

    private val routeLine = Polyline(map).apply {
        outlinePaint.strokeWidth = 14f
        outlinePaint.strokeCap = Paint.Cap.ROUND
        outlinePaint.strokeJoin = Paint.Join.ROUND
        outlinePaint.isAntiAlias = true
        infoWindow = null
        // Let taps on the line fall through to the map so waypoints can be added next to it.
        setOnClickListener { _, _, _ -> false }
    }

    private val pinIcon: Drawable? = ContextCompat.getDrawable(context, R.drawable.ic_map_pin)
    private val waypointIcon: Drawable? = ContextCompat.getDrawable(context, R.drawable.ic_waypoint)
    private val simBitmap: Bitmap? = ContextCompat.getDrawable(context, R.drawable.ic_sim_position)?.let(::toBitmap)
    private val resources = context.resources
    private var lastBearingBucket = Int.MIN_VALUE

    private val selectedMarker = Marker(map).apply {
        icon = pinIcon
        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
        infoWindow = null
        setOnMarkerClickListener { _, _ -> true }
    }

    private val simMarker = Marker(map).apply {
        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
        infoWindow = null
        setOnMarkerClickListener { _, _ -> true }
    }

    private val waypointMarkers = mutableListOf<Marker>()
    private var lastWaypoints: List<LatLng> = emptyList()
    private var lastEditing = false

    fun sync(
        selected: LatLng?,
        waypoints: List<LatLng>,
        path: List<LatLng>,
        editing: Boolean,
        sim: LatLng?,
        bearing: Float,
        routeColor: Int,
    ) {
        val o = map.overlays

        if (path.size >= 2) {
            routeLine.setPoints(path.map { GeoPoint(it.latitude, it.longitude) })
            routeLine.outlinePaint.color = routeColor
            if (routeLine !in o) o.add(routeLine)
        } else {
            o.remove(routeLine)
        }

        if (waypoints != lastWaypoints || editing != lastEditing) {
            waypointMarkers.forEach { o.remove(it) }
            waypointMarkers.clear()
            if (editing) {
                waypoints.forEach { p ->
                    val m = Marker(map).apply {
                        position = GeoPoint(p.latitude, p.longitude)
                        icon = waypointIcon
                        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                        infoWindow = null
                        setOnMarkerClickListener { _, _ -> true }
                    }
                    o.add(m)
                    waypointMarkers += m
                }
            }
            lastWaypoints = waypoints
            lastEditing = editing
        }

        if (!editing && selected != null) {
            selectedMarker.position = GeoPoint(selected.latitude, selected.longitude)
            if (selectedMarker !in o) o.add(selectedMarker)
        } else {
            o.remove(selectedMarker)
        }

        if (sim != null) {
            simMarker.position = GeoPoint(sim.latitude, sim.longitude)
            val bucket = (bearing / 5f).roundToInt()
            if (bucket != lastBearingBucket) {
                simMarker.icon = rotatedSimIcon(bucket * 5f)
                lastBearingBucket = bucket
            }
            o.remove(simMarker)
            o.add(simMarker) // keep on top
        } else {
            o.remove(simMarker)
        }

        map.invalidate()
    }

    /** Rotates the arrow bitmap clockwise by [degrees] (Android canvas convention), avoiding marker-rotation ambiguity. */
    private fun rotatedSimIcon(degrees: Float): Drawable? {
        val src = simBitmap ?: return null
        val matrix = Matrix().apply { postRotate(degrees, src.width / 2f, src.height / 2f) }
        val rotated = Bitmap.createBitmap(src, 0, 0, src.width, src.height, matrix, true)
        return BitmapDrawable(resources, rotated)
    }

    private fun toBitmap(d: Drawable): Bitmap {
        val w = d.intrinsicWidth.coerceAtLeast(1)
        val h = d.intrinsicHeight.coerceAtLeast(1)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        d.setBounds(0, 0, w, h)
        d.draw(c)
        return bmp
    }
}
