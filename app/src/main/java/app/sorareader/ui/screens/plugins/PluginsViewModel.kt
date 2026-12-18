package app.sorareader.ui.screens.plugins

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.sorareader.data.source.RepositoryBackedSourceCatalog
import app.sorareader.domain.model.PluginManifest
import app.sorareader.domain.repository.PluginRegistryStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

data class PluginEntry(val manifest: PluginManifest, val installed: Boolean)

sealed interface PluginsUiState {
    data class Loading(val message: String = "Loading manifests…") : PluginsUiState
    data class Error(val message: String) : PluginsUiState
    data class Success(val plugins: List<PluginEntry>) : PluginsUiState
}

class PluginsViewModel(
    private val registry: PluginRegistryStore,
    private val sourceCatalog: RepositoryBackedSourceCatalog,
) : ViewModel() {
    private val _uiState = MutableStateFlow<PluginsUiState>(PluginsUiState.Loading())
    val uiState: StateFlow<PluginsUiState> = _uiState

    init { refreshAvailable() }

    fun refreshAvailable() = viewModelScope.launch {
        if (_uiState.value !is PluginsUiState.Success) {
            _uiState.value = PluginsUiState.Loading("Refreshing manifests…")
        }
        val result = runCatching {
            val manifests: List<PluginManifest> = sourceCatalog.availableSourcesAsync()
                .filter { it.site.startsWith("https://") }
                .map { descriptor ->
                    PluginManifest(
                        id = descriptor.id,
                        name = descriptor.name,
                        site = descriptor.site,
                        lang = descriptor.lang,
                        version = descriptor.version,
                        url = descriptor.site,
                        iconUrl = descriptor.iconUrl,
                        hasSettings = descriptor.hasSettings,
                    )
                }
            manifests
        }
        _uiState.value = if (result.isSuccess) {
            val available: List<PluginManifest> = result.getOrThrow()
            val installed: List<PluginManifest> = registry.observePlugins().first()
            val installedById = installed.associateBy { it.id }
            val entries = (installed + available).distinctBy { it.id }.map { manifest ->
                PluginEntry(installedById[manifest.id] ?: manifest, installedById.containsKey(manifest.id))
            }.sortedWith(compareByDescending<PluginEntry> { it.installed }.thenBy { it.manifest.name.lowercase() })
            PluginsUiState.Success(entries)
        } else {
            PluginsUiState.Error(result.exceptionOrNull()?.message ?: "Failed to load manifests")
        }
    }

    fun install(manifest: PluginManifest) = viewModelScope.launch {
        // Metadata only: customJS/customCSS are intentionally never evaluated.
        registry.savePlugin(manifest.copy(enabled = true))
        refreshAvailable()
    }

    fun setEnabled(id: String, enabled: Boolean) = viewModelScope.launch {
        registry.setEnabled(id, enabled)
        refreshAvailable()
    }

    fun delete(id: String) = viewModelScope.launch {
        registry.deletePlugin(id)
        refreshAvailable()
    }
}
