@file:OptIn(ExperimentalMaterial3Api::class)

package com.gpssimlab.ui.map

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsBike
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AltRoute
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.EditLocationAlt
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gpssimlab.domain.Formatters
import com.gpssimlab.domain.MovementMode
import com.gpssimlab.domain.SearchResult
import com.gpssimlab.domain.SimulationSettings
import com.gpssimlab.domain.SimulationState
import com.gpssimlab.domain.SimulationStatus
import com.gpssimlab.domain.SimulationTarget
import com.gpssimlab.sim.DeviceReadiness
import com.gpssimlab.sim.MockLocationStatus
import com.gpssimlab.ui.components.CheckRow
import com.gpssimlab.ui.components.CoordinateDialog
import com.gpssimlab.ui.components.Permissions
import com.gpssimlab.ui.components.TextInputDialog
import com.gpssimlab.ui.theme.MonoStyle

@Composable
fun MapScreen(vm: MapViewModel) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val sim by vm.simulation.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val focus = LocalFocusManager.current

    var readiness by remember { mutableStateOf(MockLocationStatus.readiness(context)) }
    LifecycleResumeEffect(Unit) {
        // Re-check on every resume: the user may have changed the mock app or revoked a permission.
        readiness = MockLocationStatus.readiness(context)
        onPauseOrDispose { }
    }

    var showSetup by remember { mutableStateOf(false) }
    var showCoords by remember { mutableStateOf(false) }
    var saveLocationDialog by remember { mutableStateOf(false) }
    var saveRouteDialog by remember { mutableStateOf(false) }
    var startAfterPermission by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        val r = MockLocationStatus.readiness(context)
        readiness = r
        val locationOk = result[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            result[Manifest.permission.ACCESS_COARSE_LOCATION] == true ||
            r.fineLocationGranted || r.coarseLocationGranted
        if (startAfterPermission) {
            startAfterPermission = false
            when {
                !locationOk -> vm.toast("Location permission is required to run the simulation service.")
                !r.selectedAsMockApp -> showSetup = true
                else -> vm.startSimulation()
            }
        }
    }

    val attemptStart: () -> Unit = {
        val r = MockLocationStatus.readiness(context)
        readiness = r
        when {
            !(r.fineLocationGranted || r.coarseLocationGranted) -> {
                startAfterPermission = true
                permissionLauncher.launch(Permissions.forSimulation())
            }
            !r.selectedAsMockApp -> showSetup = true
            else -> {
                if (!r.notificationsGranted) permissionLauncher.launch(Permissions.forSimulation())
                vm.startSimulation()
            }
        }
    }

    LaunchedEffect(ui.pendingStart) {
        if (ui.pendingStart) {
            vm.consumePendingStart()
            attemptStart()
        }
    }

    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(ui.message) {
        val m = ui.message ?: return@LaunchedEffect
        vm.consumeMessage()
        snackbar.showSnackbar(m)
    }
    LaunchedEffect(sim.lastError) {
        val e = sim.lastError ?: return@LaunchedEffect
        vm.clearSimulationError()
        snackbar.showSnackbar(e, withDismissAction = true, duration = SnackbarDuration.Long)
    }

    Box(Modifier.fillMaxSize()) {
        OsmMap(
            modifier = Modifier.fillMaxSize(),
            initialCenter = vm.lastCenter,
            initialZoom = vm.lastZoom,
            selected = ui.selected,
            waypoints = ui.waypoints,
            path = ui.path,
            editingRoute = ui.editingRoute,
            simPosition = sim.current,
            simBearing = sim.bearingDegrees,
            followSimulation = ui.followSimulation && sim.isActive,
            camera = ui.camera,
            onCameraConsumed = vm::consumeCamera,
            onTap = { p ->
                focus.clearFocus()
                vm.dismissResults()
                vm.onMapTap(p)
            },
            onViewportSaved = vm::saveViewport,
        )

        // ---------- Top: search, status, banners ----------
        Column(
            Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SearchField(
                query = ui.query,
                searching = ui.searching,
                editingRoute = ui.editingRoute,
                onQueryChange = vm::onQueryChange,
                onSearch = { focus.clearFocus(); vm.search() },
                onClear = { vm.onQueryChange(""); vm.dismissResults() },
                onCoordinates = { showCoords = true },
            )
            if (ui.results.isNotEmpty()) {
                SearchResults(ui.results, onSelect = { focus.clearFocus(); vm.selectResult(it) })
            }
            StatusPill(sim, settings)
            if (!readiness.selectedAsMockApp && !sim.isActive) {
                SetupBanner(onFix = { showSetup = true })
            }
            ui.interrupted?.let { target ->
                InterruptedBanner(target, onResume = {
                    vm.dismissResults()
                    if (readiness.canSimulate) vm.resumeInterrupted() else showSetup = true
                }, onDismiss = vm::dismissInterrupted)
            }
        }

        // ---------- Bottom: FABs, snackbar, control panel ----------
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
        ) {
            Row(
                Modifier.fillMaxWidth().padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.End,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.End) {
                    if (sim.isActive) {
                        MapFab(
                            icon = Icons.Filled.GpsFixed,
                            description = if (ui.followSimulation) "Stop following" else "Follow simulated position",
                            active = ui.followSimulation,
                            onClick = vm::toggleFollow,
                        )
                    }
                    MapFab(Icons.Filled.MyLocation, "Center on position", active = false, onClick = vm::centerOnSimulation)
                    MapFab(
                        icon = Icons.Filled.Timeline,
                        description = if (ui.editingRoute) "Exit route mode" else "Route mode",
                        active = ui.editingRoute,
                        onClick = vm::toggleRouteEditing,
                    )
                }
            }
            SnackbarHost(snackbar)
            ControlPanel(
                ui = ui,
                sim = sim,
                settings = settings,
                onToggleExpanded = vm::togglePanel,
                onMode = { vm.setMode(it) },
                onSpeed = { vm.setSpeed(it) },
                onStart = attemptStart,
                onPause = vm::pause,
                onResume = vm::resume,
                onStop = vm::stop,
                onSaveLocation = { saveLocationDialog = true },
                onClearSelection = vm::clearSelection,
                onUndo = vm::undoWaypoint,
                onClearRoute = vm::clearRoute,
                onSnap = vm::snapToRoads,
                onUnsnap = vm::unsnap,
                onSaveRoute = { saveRouteDialog = true },
            )
            Text(
                "© OpenStreetMap contributors",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .padding(vertical = 4.dp)
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.75f), CircleShape)
                    .padding(horizontal = 8.dp, vertical = 1.dp),
            )
        }
    }

    if (showCoords) {
        CoordinateDialog(
            onConfirm = { lat, lng -> showCoords = false; vm.setCoordinates(lat, lng) },
            onDismiss = { showCoords = false },
        )
    }
    if (saveLocationDialog) {
        TextInputDialog(
            title = "Save location",
            label = "Name",
            initial = ui.selectedLabel?.substringBefore(",")?.take(60) ?: "",
            onConfirm = { saveLocationDialog = false; vm.saveSelectedLocation(it) },
            onDismiss = { saveLocationDialog = false },
        )
    }
    if (saveRouteDialog) {
        TextInputDialog(
            title = "Save route",
            label = "Route name",
            initial = ui.routeName ?: "",
            onConfirm = { saveRouteDialog = false; vm.saveRoute(it) },
            onDismiss = { saveRouteDialog = false },
        )
    }
    if (showSetup) {
        SetupSheet(
            readiness = readiness,
            onDismiss = {
                showSetup = false
                readiness = MockLocationStatus.readiness(context)
            },
            onRequestPermissions = { permissionLauncher.launch(Permissions.forSimulation()) },
            onOpenDeveloperOptions = {
                runCatching { context.startActivity(MockLocationStatus.developerSettingsIntent()) }
                    .onFailure { vm.toast("Developer options are not enabled yet. See step 1.") }
            },
            onOpenDeviceInfo = { runCatching { context.startActivity(MockLocationStatus.deviceInfoIntent()) } },
        )
    }
}

// ======================================================================
// Pieces
// ======================================================================

@Composable
private fun SearchField(
    query: String,
    searching: Boolean,
    editingRoute: Boolean,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    onClear: () -> Unit,
    onCoordinates: () -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shadowElevation = 6.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        TextField(
            value = query,
            onValueChange = onQueryChange,
            placeholder = {
                Text(if (editingRoute) "Add waypoint: place, address or lat, lng" else "Search place, address or lat, lng")
            },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            trailingIcon = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    when {
                        searching -> CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                        query.isNotEmpty() -> IconButton(onClick = onClear) { Icon(Icons.Filled.Close, "Clear search") }
                    }
                    IconButton(onClick = onCoordinates) { Icon(Icons.Filled.EditLocationAlt, "Enter coordinates") }
                }
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onSearch() }),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = Color.Transparent,
                unfocusedContainerColor = Color.Transparent,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
            ),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun SearchResults(results: List<SearchResult>, onSelect: (SearchResult) -> Unit) {
    ElevatedCard(shape = MaterialTheme.shapes.large, modifier = Modifier.fillMaxWidth()) {
        LazyColumn(Modifier.heightIn(max = 300.dp)) {
            items(results) { r ->
                ListItem(
                    headlineContent = { Text(r.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    supportingContent = if (r.subtitle != null) {
                        { Text(r.subtitle, maxLines = 2, overflow = TextOverflow.Ellipsis) }
                    } else null,
                    leadingContent = { Icon(Icons.Filled.Place, null) },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    modifier = Modifier.clickable { onSelect(r) },
                )
            }
        }
    }
}

@Composable
private fun StatusPill(sim: SimulationState, settings: SimulationSettings) {
    val (color, text) = when (sim.status) {
        SimulationStatus.IDLE -> MaterialTheme.colorScheme.outline to "Not simulating"
        SimulationStatus.STARTING -> MaterialTheme.colorScheme.tertiary to "Starting…"
        SimulationStatus.RUNNING -> Color(0xFF2EB67D) to
            if (sim.target is SimulationTarget.Route) "Simulating · ${Formatters.speedKmh(settings.speedKmh)}" else "Simulating · fixed point"
        SimulationStatus.PAUSED -> Color(0xFFF5A524) to "Paused · holding position"
        SimulationStatus.ARRIVED -> MaterialTheme.colorScheme.tertiary to "Route finished · holding position"
    }
    val pulsing = sim.status == SimulationStatus.RUNNING
    val transition = rememberInfiniteTransition(label = "pulse")
    val alpha by transition.animateFloat(
        initialValue = 1f,
        targetValue = if (pulsing) 0.25f else 1f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "alpha",
    )
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shadowElevation = 3.dp,
    ) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(10.dp).alpha(alpha).background(color, CircleShape))
            Spacer(Modifier.width(8.dp))
            Text(text, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun SetupBanner(onFix: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Warning, null, tint = MaterialTheme.colorScheme.onErrorContainer)
            Spacer(Modifier.width(12.dp))
            Text(
                "Select GPS Sim Lab as the mock location app to start simulating.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onFix) { Text("Set up") }
        }
    }
}

@Composable
private fun InterruptedBanner(target: SimulationTarget, onResume: () -> Unit, onDismiss: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.History, null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
                Spacer(Modifier.width(12.dp))
                Text(
                    "Previous simulation was interrupted: ${target.label}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) { Text("Discard") }
                TextButton(onClick = onResume) { Text("Restart it") }
            }
        }
    }
}

@Composable
private fun MapFab(icon: ImageVector, description: String, active: Boolean, onClick: () -> Unit) {
    SmallFloatingActionButton(
        onClick = onClick,
        containerColor = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
    ) {
        Icon(icon, contentDescription = description)
    }
}

@Composable
private fun ControlPanel(
    ui: MapUiState,
    sim: SimulationState,
    settings: SimulationSettings,
    onToggleExpanded: () -> Unit,
    onMode: (MovementMode) -> Unit,
    onSpeed: (Double) -> Unit,
    onStart: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onStop: () -> Unit,
    onSaveLocation: () -> Unit,
    onClearSelection: () -> Unit,
    onUndo: () -> Unit,
    onClearRoute: () -> Unit,
    onSnap: () -> Unit,
    onUnsnap: () -> Unit,
    onSaveRoute: () -> Unit,
) {
    val clipboard = LocalClipboardManager.current

    ElevatedCard(
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = 8.dp),
        modifier = Modifier.fillMaxWidth().animateContentSize(),
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            // Header
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    val title = when {
                        sim.isActive -> sim.target?.label ?: "Simulation"
                        ui.editingRoute -> ui.routeName ?: "Route mode"
                        ui.selectedLabel != null -> ui.selectedLabel
                        ui.selected != null -> "Selected point"
                        else -> "Pick a location"
                    }
                    Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val sub = when {
                        sim.isActive && sim.current != null -> sim.current.format(6)
                        ui.editingRoute -> "${ui.waypoints.size} waypoints · ${Formatters.distance(ui.routeDistance)}" +
                            if (ui.snapped) " · on roads" else ""
                        ui.selected != null -> ui.selected.format(6)
                        else -> "Tap the map, search, or enter coordinates"
                    }
                    Text(sub, style = MonoStyle, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                }
                IconButton(onClick = onToggleExpanded) {
                    Icon(if (ui.panelExpanded) Icons.Filled.ExpandMore else Icons.Filled.ExpandLess, "Toggle panel")
                }
            }

            if (sim.isActive && sim.totalDistanceMeters > 0) {
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(progress = { sim.progress }, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(4.dp))
                val remaining = (sim.totalDistanceMeters - sim.distanceTravelledMeters).coerceAtLeast(0.0)
                Text(
                    "${Formatters.distance(sim.distanceTravelledMeters)} of ${Formatters.distance(sim.totalDistanceMeters)} · " +
                        "~${Formatters.duration(remaining / settings.speedMps.coerceAtLeast(0.1))} left",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            AnimatedVisibility(ui.panelExpanded) {
                Column {
                    Spacer(Modifier.height(12.dp))
                    ModeSelector(settings.mode, onMode)
                    SpeedSlider(settings, onSpeed)

                    if (!sim.isActive) {
                        HorizontalDivider(Modifier.padding(vertical = 8.dp))
                        if (ui.editingRoute) {
                            Text(
                                "Tap the map to add waypoints. Snap to roads follows real streets for the selected mode.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                SmallAction(Icons.AutoMirrored.Filled.Undo, "Undo", enabled = ui.waypoints.isNotEmpty(), onClick = onUndo)
                                SmallAction(Icons.Filled.DeleteSweep, "Clear", enabled = ui.waypoints.isNotEmpty(), onClick = onClearRoute)
                                FilterChip(
                                    selected = ui.snapped,
                                    onClick = { if (ui.snapped) onUnsnap() else onSnap() },
                                    enabled = ui.waypoints.size >= 2 && !ui.routing,
                                    label = { Text(if (ui.routing) "Routing…" else "Snap to roads") },
                                    leadingIcon = { Icon(Icons.Filled.AltRoute, null, Modifier.size(18.dp)) },
                                )
                                SmallAction(Icons.Filled.Save, "Save", enabled = ui.hasRoute, onClick = onSaveRoute)
                            }
                        } else if (ui.selected != null) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                SmallAction(Icons.Filled.BookmarkAdd, "Save", onClick = onSaveLocation)
                                SmallAction(Icons.Filled.ContentCopy, "Copy") {
                                    clipboard.setText(AnnotatedString(ui.selected.format(6)))
                                }
                                SmallAction(Icons.Filled.Close, "Clear", onClick = onClearSelection)
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            // Primary actions
            when (sim.status) {
                SimulationStatus.IDLE -> Button(
                    onClick = onStart,
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                ) {
                    Icon(Icons.Filled.PlayArrow, null)
                    Spacer(Modifier.width(8.dp))
                    Text(if (ui.editingRoute && ui.hasRoute) "Simulate route" else "Simulate here")
                }
                SimulationStatus.STARTING -> Button(onClick = {}, enabled = false, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Text("Starting…")
                }
                else -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (sim.status == SimulationStatus.PAUSED) {
                        FilledTonalButton(onClick = onResume, modifier = Modifier.weight(1f).height(52.dp)) {
                            Icon(Icons.Filled.PlayArrow, null); Spacer(Modifier.width(6.dp)); Text("Resume")
                        }
                    } else {
                        FilledTonalButton(
                            onClick = onPause,
                            enabled = sim.target is SimulationTarget.Route && sim.status == SimulationStatus.RUNNING,
                            modifier = Modifier.weight(1f).height(52.dp),
                        ) {
                            Icon(Icons.Filled.Pause, null); Spacer(Modifier.width(6.dp)); Text("Pause")
                        }
                    }
                    OutlinedButton(
                        onClick = onStop,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier.weight(1f).height(52.dp),
                    ) {
                        Icon(Icons.Filled.Stop, null); Spacer(Modifier.width(6.dp)); Text("Stop")
                    }
                }
            }
            sim.warning?.let {
                Spacer(Modifier.height(6.dp))
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

@Composable
private fun ModeSelector(mode: MovementMode, onMode: (MovementMode) -> Unit) {
    val options = MovementMode.entries
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        options.forEachIndexed { index, m ->
            SegmentedButton(
                selected = m == mode,
                onClick = { onMode(m) },
                shape = SegmentedButtonDefaults.itemShape(index, options.size),
                icon = {
                    Icon(
                        when (m) {
                            MovementMode.WALKING -> Icons.AutoMirrored.Filled.DirectionsWalk
                            MovementMode.CYCLING -> Icons.AutoMirrored.Filled.DirectionsBike
                            MovementMode.DRIVING -> Icons.Filled.DirectionsCar
                        },
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                },
                label = { Text(m.label) },
            )
        }
    }
}

@Composable
private fun SpeedSlider(settings: SimulationSettings, onSpeed: (Double) -> Unit) {
    var dragging by remember(settings.mode) { mutableStateOf<Float?>(null) }
    val shown = dragging ?: settings.speedKmh.toFloat()
    Column(Modifier.padding(top = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Speed", style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
            Text(Formatters.speedKmh(shown.toDouble()), style = MonoStyle)
        }
        Slider(
            value = shown,
            onValueChange = { dragging = it },
            onValueChangeFinished = {
                dragging?.let { onSpeed(it.toDouble()) }
                dragging = null
            },
            valueRange = settings.mode.minSpeedKmh.toFloat()..settings.mode.maxSpeedKmh.toFloat(),
        )
    }
}

@Composable
private fun SmallAction(icon: ImageVector, label: String, enabled: Boolean = true, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        contentPadding = ButtonDefaults.ButtonWithIconContentPadding,
    ) {
        Icon(icon, null, Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(label)
    }
}

@Composable
private fun SetupSheet(
    readiness: DeviceReadiness,
    onDismiss: () -> Unit,
    onRequestPermissions: () -> Unit,
    onOpenDeveloperOptions: () -> Unit,
    onOpenDeviceInfo: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .navigationBarsPadding()
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("Set up location simulation", style = MaterialTheme.typography.titleLarge)
            Text(
                "Android only accepts simulated locations from the one app you choose in Developer options. " +
                    "This is a deliberate safety control; there is no permission dialog for it.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            CheckRow(
                readiness.developerOptionsEnabled,
                "1. Enable Developer options",
                detail = "Settings › About phone › Software information › tap Build number 7 times.",
            )
            if (!readiness.developerOptionsEnabled) {
                TextButton(onClick = onOpenDeviceInfo) { Text("Open About phone") }
            }
            CheckRow(
                readiness.selectedAsMockApp,
                "2. Select GPS Sim Lab as mock location app",
                detail = "Developer options › Select mock location app › GPS Sim Lab.",
            )
            if (!readiness.selectedAsMockApp) {
                TextButton(onClick = onOpenDeveloperOptions) { Text("Open Developer options") }
            }
            CheckRow(
                readiness.fineLocationGranted || readiness.coarseLocationGranted,
                "3. Allow location access",
                detail = "Needed to run a location foreground service and to read back fixes on the Research tab.",
            )
            if (!(readiness.fineLocationGranted || readiness.coarseLocationGranted) || !readiness.notificationsGranted) {
                TextButton(onClick = onRequestPermissions) { Text("Grant permissions") }
            }
            CheckRow(
                readiness.notificationsGranted,
                "4. Allow notifications (recommended)",
                detail = "Shows the running simulation with pause and stop controls.",
            )
            Spacer(Modifier.height(8.dp))
            Button(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) {
                Text(if (readiness.canSimulate) "Done" else "Close")
            }
        }
    }
}
