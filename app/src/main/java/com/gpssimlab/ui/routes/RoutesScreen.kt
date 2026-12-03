@file:OptIn(ExperimentalMaterial3Api::class)

package com.gpssimlab.ui.routes

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsBike
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.gpssimlab.domain.Formatters
import com.gpssimlab.domain.MovementMode
import com.gpssimlab.domain.SavedRoute
import com.gpssimlab.ui.AppViewModelProvider
import com.gpssimlab.ui.components.ConfirmDialog
import com.gpssimlab.ui.components.EmptyState
import com.gpssimlab.ui.components.TextInputDialog
import java.text.DateFormat
import java.util.Date

@Composable
fun RoutesScreen(
    onOpen: (SavedRoute) -> Unit,
    onSimulate: (SavedRoute) -> Unit,
    vm: RoutesViewModel = viewModel(factory = AppViewModelProvider.Factory),
) {
    val routes by vm.routes.collectAsStateWithLifecycle()
    var renaming by remember { mutableStateOf<SavedRoute?>(null) }
    var deleting by remember { mutableStateOf<SavedRoute?>(null) }
    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(rememberTopAppBarState())

    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        contentWindowInsets = WindowInsets(0),
        topBar = { LargeTopAppBar(title = { Text("Routes") }, scrollBehavior = scroll) },
    ) { padding ->
        val list = routes
        when {
            list == null -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            list.isEmpty() -> EmptyState(
                Icons.Filled.Timeline,
                "No saved routes yet",
                "On the Map tab, tap the route button, tap the map to drop waypoints, optionally snap to roads, then Save.",
                Modifier.padding(padding),
            )
            else -> LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding(), bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(list, key = { it.id }) { route ->
                    RouteCard(
                        route = route,
                        onOpen = { onOpen(route) },
                        onSimulate = { onSimulate(route) },
                        onRename = { renaming = route },
                        onDelete = { deleting = route },
                    )
                }
            }
        }
    }

    renaming?.let { r ->
        TextInputDialog(
            title = "Rename route", label = "Name", initial = r.name,
            onConfirm = { vm.rename(r.id, it); renaming = null },
            onDismiss = { renaming = null },
        )
    }
    deleting?.let { r ->
        ConfirmDialog(
            title = "Delete route?",
            body = "\"${r.name}\" will be removed. This can't be undone.",
            confirmText = "Delete",
            onConfirm = { vm.delete(r.id); deleting = null },
            onDismiss = { deleting = null },
        )
    }
}

@Composable
private fun RouteCard(
    route: SavedRoute,
    onOpen: () -> Unit,
    onSimulate: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    val minutes = route.distanceMeters / (route.mode.defaultSpeedKmh / 3.6)
    ElevatedCard(Modifier.fillMaxWidth().clickable(onClick = onOpen), shape = MaterialTheme.shapes.large) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    when (route.mode) {
                        MovementMode.WALKING -> Icons.AutoMirrored.Filled.DirectionsWalk
                        MovementMode.CYCLING -> Icons.AutoMirrored.Filled.DirectionsBike
                        MovementMode.DRIVING -> Icons.Filled.DirectionsCar
                    },
                    contentDescription = route.mode.label,
                    tint = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(route.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(route.createdAt)),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "More") }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(
                            text = { Text("Rename") },
                            leadingIcon = { Icon(Icons.Filled.Edit, null) },
                            onClick = { menu = false; onRename() },
                        )
                        DropdownMenuItem(
                            text = { Text("Delete") },
                            leadingIcon = { Icon(Icons.Filled.Delete, null) },
                            onClick = { menu = false; onDelete() },
                        )
                    }
                }
            }
            Spacer(Modifier.size(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AssistChip(onClick = onOpen, label = { Text(Formatters.distance(route.distanceMeters)) })
                AssistChip(onClick = onOpen, label = { Text("${route.waypoints.size} waypoints") })
                AssistChip(onClick = onOpen, label = { Text(if (route.snappedToRoads) "On roads" else "Straight") })
            }
            Text(
                "About ${Formatters.duration(minutes)} at default ${route.mode.label.lowercase()} speed",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.size(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(onClick = onSimulate) {
                    Icon(Icons.Filled.PlayArrow, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Simulate")
                }
                FilledTonalButton(onClick = onOpen) {
                    Icon(Icons.Filled.Map, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Open on map")
                }
            }
        }
    }
}
