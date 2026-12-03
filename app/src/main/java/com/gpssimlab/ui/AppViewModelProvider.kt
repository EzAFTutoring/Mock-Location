package com.gpssimlab.ui

import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.gpssimlab.GpsSimApp
import com.gpssimlab.ui.map.MapViewModel
import com.gpssimlab.ui.research.ResearchViewModel
import com.gpssimlab.ui.routes.RoutesViewModel
import com.gpssimlab.ui.saved.SavedViewModel
import com.gpssimlab.ui.settings.SettingsViewModel

object AppViewModelProvider {
    val Factory = viewModelFactory {
        initializer {
            val c = app().container
            MapViewModel(
                controller = c.simulationController,
                geocoding = c.geocodingRepository,
                routing = c.routingRepository,
                savedLocations = c.savedLocationRepository,
                routes = c.routeRepository,
                settingsRepository = c.settingsRepository,
            )
        }
        initializer { RoutesViewModel(app().container.routeRepository) }
        initializer { SavedViewModel(app().container.savedLocationRepository) }
        initializer { SettingsViewModel(app().container.settingsRepository) }
        initializer {
            val c = app().container
            ResearchViewModel(app(), c.locationProbe, c.simulationController)
        }
    }
}

private fun CreationExtras.app(): GpsSimApp = this[APPLICATION_KEY] as GpsSimApp
