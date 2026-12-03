package com.gpssimlab.sim

import android.content.Context
import android.util.Log
import androidx.core.content.ContextCompat
import com.gpssimlab.data.SettingsRepository
import com.gpssimlab.domain.SessionCodec
import com.gpssimlab.domain.SimulationSettings
import com.gpssimlab.domain.SimulationState
import com.gpssimlab.domain.SimulationStatus
import com.gpssimlab.domain.SimulationTarget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Single source of truth for simulation state, shared by the UI and [SimulationService].
 * The UI sends commands here; the service does the work and publishes progress back.
 */
class SimulationController(
    private val appContext: Context,
    private val settingsRepository: SettingsRepository,
    private val scope: CoroutineScope,
) {
    private val _state = MutableStateFlow(SimulationState())
    val state: StateFlow<SimulationState> = _state.asStateFlow()

    /** Live settings: changing speed or accuracy while running takes effect on the next tick. */
    val settings: StateFlow<SimulationSettings> =
        settingsRepository.simulationSettings.stateIn(scope, SharingStarted.Eagerly, SimulationSettings())

    @Volatile
    var pendingTarget: SimulationTarget? = null
        private set

    fun start(target: SimulationTarget) {
        pendingTarget = target
        _state.update { SimulationState(status = SimulationStatus.STARTING, target = target) }
        scope.launch { settingsRepository.setLastSession(SessionCodec.encodeTarget(target)) }
        try {
            ContextCompat.startForegroundService(appContext, SimulationService.intent(appContext, SimulationService.ACTION_START))
        } catch (e: Exception) {
            Log.e(TAG, "Could not start service", e)
            _state.update { SimulationState(lastError = "Could not start the simulation service: ${e.message}") }
        }
    }

    fun pause() = send(SimulationService.ACTION_PAUSE)
    fun resume() = send(SimulationService.ACTION_RESUME)

    fun stop() {
        scope.launch { settingsRepository.setLastSession(null) }
        if (_state.value.isActive) send(SimulationService.ACTION_STOP)
        else _state.update { SimulationState() }
    }

    fun clearError() = _state.update { it.copy(lastError = null) }

    /** A session that was running when the process died (crash, reboot, force stop, permission revoked). */
    suspend fun interruptedSession(): SimulationTarget? =
        if (_state.value.isActive) null else SessionCodec.decodeTarget(settingsRepository.lastSession())

    fun discardInterruptedSession() {
        scope.launch { settingsRepository.setLastSession(null) }
    }

    internal fun publish(transform: (SimulationState) -> SimulationState) = _state.update(transform)

    private fun send(action: String) {
        if (!_state.value.isActive) return
        try {
            appContext.startService(SimulationService.intent(appContext, action))
        } catch (e: Exception) {
            Log.e(TAG, "Could not deliver $action", e)
        }
    }

    private companion object {
        const val TAG = "SimulationController"
    }
}
