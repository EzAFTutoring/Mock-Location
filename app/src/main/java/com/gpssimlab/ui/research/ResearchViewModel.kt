package com.gpssimlab.ui.research

import android.app.Application
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gpssimlab.domain.SimulationState
import com.gpssimlab.research.LocationProbe
import com.gpssimlab.research.LocationSample
import com.gpssimlab.sim.DeviceReadiness
import com.gpssimlab.sim.MockLocationStatus
import com.gpssimlab.sim.SimulationController
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SourceState(
    val name: String,
    val latest: LocationSample? = null,
    val count: Int = 0,
    val error: String? = null,
)

data class ResearchUiState(
    val readiness: DeviceReadiness? = null,
    val providers: List<Pair<String, Boolean>> = emptyList(),
    val listening: Boolean = false,
    val sources: Map<String, SourceState> = emptyMap(),
)

class ResearchViewModel(
    private val app: Application,
    private val probe: LocationProbe,
    controller: SimulationController,
) : ViewModel() {

    private val _ui = MutableStateFlow(ResearchUiState())
    val ui: StateFlow<ResearchUiState> = _ui.asStateFlow()
    val simulation: StateFlow<SimulationState> = controller.state

    private val jobs = mutableListOf<Job>()

    fun refresh() = _ui.update {
        it.copy(readiness = MockLocationStatus.readiness(app), providers = probe.providerSummary())
    }

    fun startListening() {
        stopListening()
        val names = probe.platformSources.map { "LocationManager · $it" } + PLAY_FUSED
        _ui.update { s -> s.copy(listening = true, sources = names.associateWith { SourceState(it) }) }

        probe.platformSources.forEach { provider ->
            val key = "LocationManager · $provider"
            jobs += viewModelScope.launch {
                probe.observePlatform(provider)
                    .catch { e -> setError(key, e) }
                    .collect { sample -> record(key, sample) }
            }
        }
        jobs += viewModelScope.launch {
            probe.observePlayServicesFused()
                .catch { e -> setError(PLAY_FUSED, e) }
                .collect { sample -> record(PLAY_FUSED, sample) }
        }
    }

    fun stopListening() {
        jobs.forEach { it.cancel() }
        jobs.clear()
        _ui.update { it.copy(listening = false) }
    }

    private fun record(key: String, sample: LocationSample) = _ui.update { s ->
        val prev = s.sources[key] ?: SourceState(key)
        s.copy(sources = s.sources + (key to prev.copy(latest = sample, count = prev.count + 1, error = null)))
    }

    private fun setError(key: String, e: Throwable) = _ui.update { s ->
        val prev = s.sources[key] ?: SourceState(key)
        val msg = when (e) {
            is SecurityException -> "Location permission not granted"
            else -> e.message ?: e.javaClass.simpleName
        }
        s.copy(sources = s.sources + (key to prev.copy(error = msg)))
    }

    override fun onCleared() {
        stopListening()
        super.onCleared()
    }

    companion object {
        const val PLAY_FUSED = "Play services · Fused"
    }
}
