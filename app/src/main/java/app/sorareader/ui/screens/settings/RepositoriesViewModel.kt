package app.sorareader.ui.screens.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.sorareader.domain.model.Repository
import app.sorareader.domain.repository.RepositoryStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface RepositoriesUiState {
    data class Loading(val message: String = "Loading repositories…") : RepositoriesUiState
    data class Success(val repos: List<Repository>, val error: String? = null) : RepositoriesUiState
}

class RepositoriesViewModel(private val store: RepositoryStore) : ViewModel() {
    val repos: StateFlow<List<Repository>> = store.observeRepositories()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    private val _uiState = MutableStateFlow<RepositoriesUiState>(RepositoriesUiState.Loading())
    val uiState: StateFlow<RepositoriesUiState> = _uiState

    init {
        viewModelScope.launch { _uiState.value = RepositoriesUiState.Success(store.snapshot()) }
    }

    fun add(url: String) {
        if (url.isBlank()) return
        viewModelScope.launch {
            val result = runCatching { store.addRepository(url) }
            _uiState.value = RepositoriesUiState.Success(store.snapshot(), result.exceptionOrNull()?.message)
        }
    }

    fun toggle(id: Long, enabled: Boolean) = viewModelScope.launch {
        val repo = store.snapshot().firstOrNull { it.id == id } ?: return@launch
        store.updateRepository(repo.copy(enabled = enabled))
        _uiState.value = RepositoriesUiState.Success(store.snapshot())
    }

    fun delete(id: Long) = viewModelScope.launch {
        store.deleteRepository(id)
        _uiState.value = RepositoriesUiState.Success(store.snapshot())
    }
}
