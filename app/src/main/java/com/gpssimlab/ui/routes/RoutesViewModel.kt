package com.gpssimlab.ui.routes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gpssimlab.data.RouteRepository
import com.gpssimlab.domain.SavedRoute
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class RoutesViewModel(private val repo: RouteRepository) : ViewModel() {
    val routes: StateFlow<List<SavedRoute>?> =
        repo.routes.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun rename(id: Long, name: String) = viewModelScope.launch { repo.rename(id, name) }
    fun delete(id: Long) = viewModelScope.launch { repo.delete(id) }
}
