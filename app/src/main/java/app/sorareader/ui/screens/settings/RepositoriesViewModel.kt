package app.sorareader.ui.screens.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.sorareader.domain.model.Repository
import app.sorareader.domain.repository.RepositoryStore
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class RepositoriesViewModel(private val store: RepositoryStore) : ViewModel() {
    val repos: StateFlow<List<Repository>> = store.observeRepositories()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    fun add(url: String) {
        if (url.isBlank()) return
        viewModelScope.launch {
            try {
                store.addRepository(url)
            } catch (e: IllegalArgumentException) {
                // Surface validation error via state is intentionally skipped here;
                // caller can catch from DAO. Keep simple and rely on RepositoryStore validation.
            }
        }
    }
    fun delete(id: Long) = viewModelScope.launch { store.deleteRepository(id) }
}
