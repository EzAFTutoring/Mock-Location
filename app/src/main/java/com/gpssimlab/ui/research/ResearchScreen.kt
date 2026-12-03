@file:OptIn(ExperimentalMaterial3Api::class)

package com.gpssimlab.ui.research

import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.gpssimlab.research.LocationSample
import com.gpssimlab.ui.AppViewModelProvider
import com.gpssimlab.ui.components.CheckRow
import com.gpssimlab.ui.components.Permissions
import com.gpssimlab.ui.theme.MonoStyle
import java.util.Locale

/**
 * Shows, live, what any app on this device can learn about the current location and whether it is simulated.
 * This is the "detection architecture" made visible: the mock flag is set by the OS and cannot be cleared here.
 */
@Composable
fun ResearchScreen(vm: ResearchViewModel = viewModel(factory = AppViewModelProvider.Factory)) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val sim by vm.simulation.collectAsStateWithLifecycle()
    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(rememberTopAppBarState())

    LifecycleResumeEffect(Unit) {
        vm.refresh()
        onPauseOrDispose { }
    }
    DisposableEffect(Unit) { onDispose { vm.stopListening() } }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        vm.refresh()
        if (it.values.any { granted -> granted }) vm.startListening()
    }

    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        contentWindowInsets = WindowInsets(0),
        topBar = {
            LargeTopAppBar(
                title = { Text("Research") },
                actions = { IconButton(onClick = vm::refresh) { Icon(Icons.Filled.Refresh, "Refresh") } },
                scrollBehavior = scroll,
            )
        },
    ) { padding ->
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding(), bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                SectionCard("This device") {
                    val r = ui.readiness
                    InfoLine("Android", "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
                    InfoLine("Device", "${Build.MANUFACTURER} ${Build.MODEL}")
                    InfoLine("Simulation", sim.status.name.lowercase().replaceFirstChar { it.uppercase() })
                    Spacer(Modifier.height(8.dp))
                    if (r != null) {
                        CheckRow(r.developerOptionsEnabled, "Developer options enabled")
                        CheckRow(r.selectedAsMockApp, "This app is the selected mock location app", detail = "AppOps: MOCK_LOCATION")
                        CheckRow(r.fineLocationGranted, "Precise location permission")
                        CheckRow(r.coarseLocationGranted, "Approximate location permission")
                        CheckRow(r.locationServicesEnabled, "Device location turned on")
                    }
                }
            }
            item {
                SectionCard("Location providers") {
                    if (ui.providers.isEmpty()) Text("No providers reported.", style = MaterialTheme.typography.bodySmall)
                    ui.providers.forEach { (name, enabled) -> InfoLine(name, if (enabled) "enabled" else "disabled") }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "While simulating, \"gps\" (and \"network\" if enabled in Settings) are replaced by test providers.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            item {
                SectionCard("Live readback") {
                    Text(
                        "Subscribes to the same APIs other apps use and shows exactly what they receive, " +
                            "including Location.isMock(). Start a simulation, then compare.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(10.dp))
                    if (ui.listening) {
                        OutlinedButton(onClick = vm::stopListening, modifier = Modifier.fillMaxWidth()) { Text("Stop listening") }
                    } else {
                        Button(
                            onClick = {
                                val r = ui.readiness
                                if (r != null && (r.fineLocationGranted || r.coarseLocationGranted)) vm.startListening()
                                else permissionLauncher.launch(Permissions.location)
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text("Start listening") }
                    }
                }
            }
            items(ui.sources.values.toList(), key = { it.name }) { source ->
                SourceCard(source)
            }
            item { ExplainerCard() }
        }
    }
}

@Composable
private fun SourceCard(source: SourceState) {
    ElevatedCard(shape = MaterialTheme.shapes.large, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(source.name, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                source.latest?.let { MockChip(it.isMock) }
            }
            Spacer(Modifier.height(6.dp))
            when {
                source.error != null -> Text(source.error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                source.latest == null -> Text("Waiting for a fix…", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                else -> SampleDetails(source.latest, source.count)
            }
        }
    }
}

@Composable
private fun MockChip(isMock: Boolean) {
    AssistChip(
        onClick = {},
        label = { Text(if (isMock) "isMock = true" else "isMock = false") },
        colors = AssistChipDefaults.assistChipColors(
            containerColor = if (isMock) Color(0x33F5A524) else Color(0x332EB67D),
        ),
    )
}

@Composable
private fun SampleDetails(s: LocationSample, count: Int) {
    fun f(v: Number?, unit: String, digits: Int = 1) =
        if (v == null) "n/a" else String.format(Locale.US, "%.${digits}f %s", v.toDouble(), unit)

    InfoLine("Position", String.format(Locale.US, "%.6f, %.6f", s.latitude, s.longitude))
    InfoLine("Provider field", s.provider ?: "n/a")
    InfoLine("Accuracy", f(s.accuracy, "m"))
    InfoLine("Altitude", f(s.altitude, "m"))
    InfoLine("Speed", f(s.speed, "m/s"))
    InfoLine("Bearing", f(s.bearing, "°", 0))
    InfoLine("Fix age", "${s.ageMillis} ms")
    InfoLine("isFromMockProvider()", s.isFromMockProviderLegacy.toString())
    InfoLine("Extras", if (s.extrasKeys.isEmpty()) "none" else s.extrasKeys.joinToString())
    InfoLine("Updates received", count.toString())
}

@Composable
private fun ExplainerCard() {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("How apps recognise simulated locations", style = MaterialTheme.typography.titleSmall)
            Bullet("Every fix pushed through a test provider or Play services mock mode is stamped mock by the OS. On Android 12+ apps read it with Location.isMock(); older code uses isFromMockProvider(). Both report the same flag.")
            Bullet("Apps can also check whether any installed app requests ACCESS_MOCK_LOCATION, compare GPS with Wi-Fi/cell positioning, look at GNSS satellite status (a test provider produces no satellites), or use Play Integrity on the server side.")
            Bullet("A normal app, including this one, cannot clear the mock flag, hide itself from other apps, or fake satellite data. Those require root, a modified system image, or privileged system permissions.")
            Bullet("So this tool is for testing your own location-aware apps and studying the platform. Apps that refuse mock locations are working as designed.")
            HorizontalDivider()
            Text("Full write-up: docs/MOCK_LOCATION_ARCHITECTURE.md in the repository.", style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun Bullet(text: String) {
    Row {
        Text("•", modifier = Modifier.width(14.dp), fontWeight = FontWeight.Bold)
        Text(text, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun SectionCard(title: String, content: @Composable () -> Unit) {
    ElevatedCard(shape = MaterialTheme.shapes.large, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            content()
        }
    }
}

@Composable
private fun InfoLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(0.45f))
        Text(value, style = MonoStyle, modifier = Modifier.weight(0.55f))
    }
}
