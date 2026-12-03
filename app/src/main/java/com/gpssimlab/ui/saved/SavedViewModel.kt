package com.gpssimlab.ui.saved

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gpssimlab.data.SavedLocationRepository
import com.gpssimlab.domain.SavedLocation
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SavedViewModel(private val repo: SavedLocationRepository) : ViewModel() {
    val locations: StateFlow<List<SavedLocation>?> =
        repo.locations.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun rename(id: Long, name: String) = viewModelScope.launch { repo.rename(id, name) }
    fun delete(id: Long) = viewModelScope.launch { repo.delete(id) }
}
