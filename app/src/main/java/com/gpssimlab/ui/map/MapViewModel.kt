package com.gpssimlab.ui.map

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gpssimlab.data.AppPreferences
import com.gpssimlab.data.GeocodingRepository
import com.gpssimlab.data.RouteRepository
import com.gpssimlab.data.RoutingRepository
import com.gpssimlab.data.SavedLocationRepository
import com.gpssimlab.data.SettingsRepository
import com.gpssimlab.domain.GeoMath
import com.gpssimlab.domain.LatLng
import com.gpssimlab.domain.MovementMode
import com.gpssimlab.domain.SavedLocation
import com.gpssimlab.domain.SavedRoute
import com.gpssimlab.domain.SearchResult
import com.gpssimlab.domain.SimulationSettings
import com.gpssimlab.domain.SimulationState
import com.gpssimlab.domain.SimulationTarget
import com.gpssimlab.sim.SimulationController
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** One-shot camera instruction for the map. [nonce] makes repeated requests to the same place distinct. */
data class CameraRequest(
    val target: LatLng? = null,
    val zoom: Double? = null,
    val bounds: List<LatLng>? = null,
    val nonce: Long = System.nanoTime(),
)

data class MapUiState(
    val query: String = "",
    val searching: Boolean = false,
    val results: List<SearchResult> = emptyList(),
    val selected: LatLng? = null,
    val selectedLabel: String? = null,
    val editingRoute: Boolean = false,
    val waypoints: List<LatLng> = emptyList(),
    val path: List<LatLng> = emptyList(),
    val snapped: Boolean = false,
    val routing: Boolean = false,
    val routeName: String? = null,
    val camera: CameraRequest? = null,
    val message: String? = null,
    val interrupted: SimulationTarget? = null,
    val panelExpanded: Boolean = true,
    val followSimulation: Boolean = false,
    /** Set by other screens ("Simulate" on a saved route); the map screen runs the permission-checked start. */
    val pendingStart: Boolean = false,
) {
    val routeDistance: Double get() = GeoMath.pathLength(path)
    val hasRoute: Boolean get() = path.size >= 2
}

class MapViewModel(
    private val controller: SimulationController,
    private val geocoding: GeocodingRepository,
    private val routing: RoutingRepository,
    private val savedLocations: SavedLocationRepository,
    private val routes: RouteRepository,
    private val settingsRepository: SettingsRepository,
) : ViewModel() {

    private val _ui = MutableStateFlow(MapUiState())
    val ui: StateFlow<MapUiState> = _ui.asStateFlow()

    val simulation: StateFlow<SimulationState> = controller.state
    val settings: StateFlow<SimulationSettings> = controller.settings
    val appPreferences: StateFlow<AppPreferences> =
        settingsRepository.appPreferences.stateIn(viewModelScope, SharingStarted.Eagerly, AppPreferences())

    /** Last viewport, restored when the map screen is recreated after switching tabs. */
    var lastCenter: LatLng = LatLng(43.6532, -79.3832)
        private set
    var lastZoom: Double = 13.0
        private set

    private var searchJob: Job? = null
    private var reverseJob: Job? = null
    private var routingJob: Job? = null

    init {
        viewModelScope.launch {
            controller.interruptedSession()?.let { s -> _ui.update { it.copy(interrupted = s) } }
        }
    }

    // ---------- Search ----------

    fun onQueryChange(q: String) = _ui.update { it.copy(query = q, results = if (q.isBlank()) emptyList() else it.results) }

    fun search() {
        val q = _ui.value.query
        if (q.isBlank()) return
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            _ui.update { it.copy(searching = true) }
            geocoding.search(q)
                .onSuccess { results ->
                    if (results.size == 1) selectResult(results.first())
                    else _ui.update { it.copy(results = results) }
                }
                .onFailure { e -> toast(e.message ?: "Search failed") }
            _ui.update { it.copy(searching = false) }
        }
    }

    fun selectResult(r: SearchResult) {
        _ui.update { it.copy(results = emptyList(), query = r.title) }
        if (_ui.value.editingRoute) {
            addWaypoint(r.position)
            _ui.update { it.copy(camera = CameraRequest(r.position, 16.0)) }
        } else {
            select(r.position, r.subtitle ?: r.title, zoom = 16.0)
        }
    }

    fun dismissResults() = _ui.update { it.copy(results = emptyList()) }

    // ---------- Selection ----------

    fun onMapTap(p: LatLng) {
        if (_ui.value.editingRoute) addWaypoint(p) else select(p, null, zoom = null)
    }

    fun setCoordinates(lat: Double, lng: Double) {
        val p = runCatching { LatLng(lat, lng) }.getOrElse {
            toast(it.message ?: "Invalid coordinates"); return
        }
        if (_ui.value.editingRoute) {
            addWaypoint(p)
            _ui.update { it.copy(camera = CameraRequest(p, 16.0)) }
        } else select(p, null, zoom = 16.0)
    }

    private fun select(p: LatLng, label: String?, zoom: Double?) {
        _ui.update {
            it.copy(
                selected = p,
                selectedLabel = label,
                panelExpanded = true,
                camera = if (zoom != null) CameraRequest(p, zoom) else it.camera,
            )
        }
        if (label == null) {
            reverseJob?.cancel()
            reverseJob = viewModelScope.launch {
                val name = geocoding.reverse(p)
                if (name != null && _ui.value.selected == p) _ui.update { it.copy(selectedLabel = name) }
            }
        }
    }

    fun clearSelection() = _ui.update { it.copy(selected = null, selectedLabel = null) }

    fun focusSavedLocation(location: SavedLocation) {
        _ui.update { it.copy(editingRoute = false) }
        select(location.position, location.name, zoom = 16.0)
    }

    fun saveSelectedLocation(name: String) {
        val p = _ui.value.selected ?: return
        viewModelScope.launch {
            runCatching { savedLocations.save(name, p) }
                .onSuccess { toast("Location saved") }
                .onFailure { toast("Couldn't save: ${it.message}") }
        }
    }

    // ---------- Route editing ----------

    fun toggleRouteEditing() = _ui.update {
        val on = !it.editingRoute
        val seed = if (on && it.waypoints.isEmpty() && it.selected != null) listOf(it.selected) else it.waypoints
        it.copy(
            editingRoute = on,
            waypoints = seed,
            path = if (it.snapped) it.path else seed,
            panelExpanded = true,
        )
    }

    fun addWaypoint(p: LatLng) = _ui.update {
        val w = it.waypoints + p
        it.copy(waypoints = w, path = w, snapped = false)
    }

    fun undoWaypoint() = _ui.update {
        val w = it.waypoints.dropLast(1)
        it.copy(waypoints = w, path = w, snapped = false)
    }

    fun clearRoute() = _ui.update {
        it.copy(waypoints = emptyList(), path = emptyList(), snapped = false, routeName = null)
    }

    fun snapToRoads() {
        val w = _ui.value.waypoints
        if (w.size < 2) {
            toast("Add at least two waypoints first"); return
        }
        routingJob?.cancel()
        routingJob = viewModelScope.launch {
            _ui.update { it.copy(routing = true) }
            routing.route(w, settings.value.mode)
                .onSuccess { path ->
                    _ui.update { it.copy(path = path, snapped = true, camera = CameraRequest(bounds = path)) }
                }
                .onFailure { e -> toast("Road snapping unavailable: ${e.message}. Using straight lines.") }
            _ui.update { it.copy(routing = false) }
        }
    }

    fun unsnap() = _ui.update { it.copy(path = it.waypoints, snapped = false) }

    fun saveRoute(name: String) {
        val s = _ui.value
        if (!s.hasRoute) {
            toast("A route needs at least two points"); return
        }
        viewModelScope.launch {
            runCatching { routes.save(name, s.waypoints, s.path, settings.value.mode) }
                .onSuccess {
                    _ui.update { it.copy(routeName = name) }
                    toast("Route saved")
                }
                .onFailure { toast("Couldn't save route: ${it.message}") }
        }
    }

    fun loadRoute(route: SavedRoute) {
        _ui.update {
            it.copy(
                editingRoute = true,
                waypoints = route.waypoints,
                path = route.path,
                snapped = route.snappedToRoads,
                routeName = route.name,
                panelExpanded = true,
                camera = CameraRequest(bounds = route.path),
            )
        }
        if (route.mode != settings.value.mode) setMode(route.mode)
    }

    // ---------- Simulation ----------

    /** Returns true if a simulation was requested. */
    fun startSimulation(): Boolean {
        val s = _ui.value
        val target: SimulationTarget = when {
            s.editingRoute && s.hasRoute -> SimulationTarget.Route(s.path, s.routeName ?: "Custom route")
            s.editingRoute && s.waypoints.size == 1 -> SimulationTarget.Point(s.waypoints.first(), "Waypoint")
            s.selected != null -> SimulationTarget.Point(s.selected, s.selectedLabel ?: s.selected.format(5))
            else -> {
                toast(if (s.editingRoute) "Tap the map to add route waypoints" else "Tap the map or search to pick a location")
                return false
            }
        }
        controller.start(target)
        _ui.update { it.copy(interrupted = null) }
        return true
    }

    fun pause() = controller.pause()
    fun resume() = controller.resume()
    fun stop() = controller.stop()
    fun clearSimulationError() = controller.clearError()

    fun resumeInterrupted() {
        val t = _ui.value.interrupted ?: return
        _ui.update { it.copy(interrupted = null) }
        controller.start(t)
    }

    fun dismissInterrupted() {
        _ui.update { it.copy(interrupted = null) }
        controller.discardInterruptedSession()
    }

    fun setMode(mode: MovementMode) = viewModelScope.launch {
        settingsRepository.updateSimulation { it.copy(mode = mode, speedKmh = mode.defaultSpeedKmh) }
    }

    fun setSpeed(kmh: Double) = viewModelScope.launch {
        settingsRepository.updateSimulation {
            it.copy(speedKmh = kmh.coerceIn(it.mode.minSpeedKmh, it.mode.maxSpeedKmh))
        }
    }

    fun centerOnSimulation() {
        val p = simulation.value.current ?: _ui.value.selected ?: return
        _ui.update { it.copy(camera = CameraRequest(p, null)) }
    }

    fun requestStart() = _ui.update { it.copy(pendingStart = true) }
    fun consumePendingStart() = _ui.update { it.copy(pendingStart = false) }
    fun toggleFollow() = _ui.update { it.copy(followSimulation = !it.followSimulation) }

    fun saveViewport(center: LatLng, zoom: Double) {
        lastCenter = center
        lastZoom = zoom
    }

    fun togglePanel() = _ui.update { it.copy(panelExpanded = !it.panelExpanded) }

    // ---------- One-shot plumbing ----------

    fun consumeCamera() = _ui.update { it.copy(camera = null) }
    fun consumeMessage() = _ui.update { it.copy(message = null) }
    fun toast(text: String) = _ui.update { it.copy(message = text) }
}
