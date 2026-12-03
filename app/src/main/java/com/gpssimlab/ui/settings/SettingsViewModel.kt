package com.gpssimlab.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gpssimlab.data.AppPreferences
import com.gpssimlab.data.SettingsRepository
import com.gpssimlab.domain.SimulationSettings
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(private val repo: SettingsRepository) : ViewModel() {
    val simulation: StateFlow<SimulationSettings> =
        repo.simulationSettings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SimulationSettings())
    val app: StateFlow<AppPreferences> =
        repo.appPreferences.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppPreferences())

    fun updateSimulation(transform: (SimulationSettings) -> SimulationSettings) =
        viewModelScope.launch { repo.updateSimulation(transform) }

    fun updateApp(transform: (AppPreferences) -> AppPreferences) =
        viewModelScope.launch { repo.updateApp(transform) }

    fun resetSimulation() = viewModelScope.launch { repo.updateSimulation { SimulationSettings() } }
}
