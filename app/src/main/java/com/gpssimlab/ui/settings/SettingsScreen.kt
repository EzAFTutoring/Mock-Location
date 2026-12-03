@file:OptIn(ExperimentalMaterial3Api::class)

package com.gpssimlab.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.gpssimlab.BuildConfig
import com.gpssimlab.data.ThemeMode
import com.gpssimlab.sim.MockLocationStatus
import com.gpssimlab.ui.AppViewModelProvider
import com.gpssimlab.ui.theme.MonoStyle
import java.util.Locale

@Composable
fun SettingsScreen(
    onOpenResearch: () -> Unit,
    vm: SettingsViewModel = viewModel(factory = AppViewModelProvider.Factory),
) {
    val sim by vm.simulation.collectAsStateWithLifecycle()
    val app by vm.app.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(rememberTopAppBarState())

    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        contentWindowInsets = WindowInsets(0),
        topBar = { LargeTopAppBar(title = { Text("Settings") }, scrollBehavior = scroll) },
    ) { padding ->
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding(), bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Group("Appearance") {
                    Text("Theme", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(horizontal = 16.dp))
                    Spacer(Modifier.height(8.dp))
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                        ThemeMode.entries.forEachIndexed { i, mode ->
                            SegmentedButton(
                                selected = app.themeMode == mode,
                                onClick = { vm.updateApp { it.copy(themeMode = mode) } },
                                shape = SegmentedButtonDefaults.itemShape(i, ThemeMode.entries.size),
                                label = { Text(mode.name.lowercase().replaceFirstChar { c -> c.uppercase() }) },
                            )
                        }
                    }
                    SwitchRow(
                        "Dynamic colour",
                        "Use colours from your wallpaper (Material You)",
                        app.dynamicColor,
                    ) { v -> vm.updateApp { it.copy(dynamicColor = v) } }
                }
            }
            item {
                Group("Simulated fix") {
                    SliderRow(
                        title = "Altitude",
                        value = sim.altitudeMeters.toFloat(),
                        range = -100f..4000f,
                        display = { "%.0f m".format(Locale.US, it) },
                    ) { v -> vm.updateSimulation { it.copy(altitudeMeters = v.toDouble()) } }
                    SliderRow(
                        title = "Horizontal accuracy",
                        value = sim.accuracyMeters,
                        range = 1f..100f,
                        display = { "%.0f m".format(Locale.US, it) },
                    ) { v -> vm.updateSimulation { it.copy(accuracyMeters = v) } }
                    SwitchRow(
                        "Bearing follows route",
                        "Point in the direction of travel. Turn off to use a fixed bearing.",
                        sim.followRouteBearing,
                    ) { v -> vm.updateSimulation { it.copy(followRouteBearing = v) } }
                    if (!sim.followRouteBearing) {
                        SliderRow(
                            title = "Fixed bearing",
                            value = sim.fixedBearingDegrees,
                            range = 0f..359f,
                            display = { "%.0f°".format(Locale.US, it) },
                        ) { v -> vm.updateSimulation { it.copy(fixedBearingDegrees = v) } }
                    }
                    SliderRow(
                        title = "Update interval",
                        value = sim.updateIntervalMs.toFloat(),
                        range = 200f..5000f,
                        display = { "%.1f s".format(Locale.US, it / 1000f) },
                    ) { v -> vm.updateSimulation { it.copy(updateIntervalMs = (v / 100f).toLong() * 100L) } }
                    SwitchRow(
                        "Realistic GPS scatter",
                        "Adds random wander scaled to the accuracy setting.",
                        sim.gpsNoise,
                    ) { v -> vm.updateSimulation { it.copy(gpsNoise = v) } }
                }
            }
            item {
                Group("Routes") {
                    SwitchRow("Loop routes", "Start again from the first point instead of stopping at the end.", sim.loopRoute) { v ->
                        vm.updateSimulation { it.copy(loopRoute = v) }
                    }
                }
            }
            item {
                Group("Providers") {
                    SwitchRow(
                        "Simulate network provider",
                        "Also replace the \"network\" provider, not just \"gps\". Applies on next start.",
                        sim.mockNetworkProvider,
                    ) { v -> vm.updateSimulation { it.copy(mockNetworkProvider = v) } }
                    SwitchRow(
                        "Simulate Play services fused location",
                        "Feed FusedLocationProviderClient too (most apps use it). Applies on next start.",
                        sim.useFusedProvider,
                    ) { v -> vm.updateSimulation { it.copy(useFusedProvider = v) } }
                    TextButton(onClick = { vm.resetSimulation() }, modifier = Modifier.padding(horizontal = 8.dp)) {
                        Text("Reset simulation settings")
                    }
                }
            }
            item {
                Group("System") {
                    LinkRow("Developer options", "Choose the mock location app") {
                        runCatching { context.startActivity(MockLocationStatus.developerSettingsIntent()) }
                    }
                    LinkRow("App permissions", "Location and notifications") {
                        runCatching { context.startActivity(MockLocationStatus.appSettingsIntent(context)) }
                    }
                    LinkRow("Location settings", "Turn device location on or off") {
                        runCatching { context.startActivity(MockLocationStatus.locationSettingsIntent()) }
                    }
                    LinkRow("How detection works", "Live mock-flag readback and limitations", onOpenResearch)
                }
            }
            item {
                Group("About") {
                    ListItem(
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        headlineContent = { Text("GPS Sim Lab") },
                        supportingContent = {
                            Text(
                                "Version ${BuildConfig.VERSION_NAME}. For testing your own location-aware apps and " +
                                    "studying Android's location stack. Map data © OpenStreetMap contributors. " +
                                    "Routing by OSRM (routing.openstreetmap.de).",
                            )
                        },
                    )
                    Text(
                        BuildConfig.APPLICATION_ID,
                        style = MonoStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun Group(title: String, content: @Composable () -> Unit) {
    ElevatedCard(shape = MaterialTheme.shapes.large, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(vertical = 12.dp)) {
            Text(
                title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
            content()
        }
    }
}

@Composable
private fun SwitchRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    ListItem(
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        headlineContent = { Text(title) },
        supportingContent = { Text(subtitle) },
        trailingContent = { Switch(checked = checked, onCheckedChange = onChange) },
        modifier = Modifier.clickable { onChange(!checked) },
    )
}

@Composable
private fun LinkRow(title: String, subtitle: String, onClick: () -> Unit) {
    ListItem(
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        headlineContent = { Text(title) },
        supportingContent = { Text(subtitle) },
        modifier = Modifier.clickable(onClick = onClick),
    )
}

@Composable
private fun SliderRow(
    title: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    display: (Float) -> String,
    onCommit: (Float) -> Unit,
) {
    var dragging by remember { mutableStateOf<Float?>(null) }
    val shown = (dragging ?: value).coerceIn(range.start, range.endInclusive)
    Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Text(display(shown), style = MonoStyle)
        }
        Slider(
            value = shown,
            onValueChange = { dragging = it },
            onValueChangeFinished = {
                dragging?.let(onCommit)
                dragging = null
            },
            valueRange = range,
        )
    }
}
