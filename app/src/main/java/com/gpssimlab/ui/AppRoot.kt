package com.gpssimlab.ui

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.gpssimlab.ui.map.MapScreen
import com.gpssimlab.ui.map.MapViewModel
import com.gpssimlab.ui.research.ResearchScreen
import com.gpssimlab.ui.routes.RoutesScreen
import com.gpssimlab.ui.saved.SavedScreen
import com.gpssimlab.ui.settings.SettingsScreen

enum class Destination(val route: String, val label: String, val icon: ImageVector) {
    MAP("map", "Map", Icons.Filled.Map),
    ROUTES("routes", "Routes", Icons.Filled.Timeline),
    SAVED("saved", "Saved", Icons.Filled.Bookmarks),
    RESEARCH("research", "Research", Icons.Filled.Science),
    SETTINGS("settings", "Settings", Icons.Filled.Settings),
}

@Composable
fun AppRoot() {
    val nav = rememberNavController()
    // Activity-scoped so other tabs can hand routes/locations to the map.
    val mapVm: MapViewModel = viewModel(factory = AppViewModelProvider.Factory)
    val backStack by nav.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route

    Scaffold(
        contentWindowInsets = WindowInsets(0),
        bottomBar = {
            NavigationBar {
                Destination.entries.forEach { d ->
                    NavigationBarItem(
                        selected = currentRoute == d.route,
                        onClick = { nav.goTo(d) },
                        icon = { Icon(d.icon, contentDescription = null) },
                        label = { Text(d.label) },
                    )
                }
            }
        },
    ) { padding ->
        NavHost(
            navController = nav,
            startDestination = Destination.MAP.route,
            modifier = Modifier.padding(bottom = padding.calculateBottomPadding()),
        ) {
            composable(Destination.MAP.route) { MapScreen(mapVm) }
            composable(Destination.ROUTES.route) {
                RoutesScreen(
                    onOpen = { route ->
                        mapVm.loadRoute(route)
                        nav.goTo(Destination.MAP)
                    },
                    onSimulate = { route ->
                        mapVm.loadRoute(route)
                        mapVm.requestStart()
                        nav.goTo(Destination.MAP)
                    },
                )
            }
            composable(Destination.SAVED.route) {
                SavedScreen(
                    onOpen = { loc ->
                        mapVm.focusSavedLocation(loc)
                        nav.goTo(Destination.MAP)
                    },
                    onSimulate = { loc ->
                        mapVm.focusSavedLocation(loc)
                        mapVm.requestStart()
                        nav.goTo(Destination.MAP)
                    },
                )
            }
            composable(Destination.RESEARCH.route) { ResearchScreen() }
            composable(Destination.SETTINGS.route) { SettingsScreen(onOpenResearch = { nav.goTo(Destination.RESEARCH) }) }
        }
    }
}

private fun NavHostController.goTo(d: Destination) {
    navigate(d.route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
