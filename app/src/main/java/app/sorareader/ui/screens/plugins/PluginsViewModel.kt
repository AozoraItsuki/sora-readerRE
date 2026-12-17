package app.sorareader.ui.screens.plugins

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.sorareader.data.source.RepositoryBackedSourceCatalog
import app.sorareader.domain.model.PluginManifest
import app.sorareader.domain.repository.PluginRegistryStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class PluginEntry(val manifest: PluginManifest, val installed: Boolean)

class PluginsViewModel(
    private val registry: PluginRegistryStore,
    private val sourceCatalog: RepositoryBackedSourceCatalog,
) : ViewModel() {
    private val available = MutableStateFlow<List<PluginManifest>>(emptyList())

    val plugins: StateFlow<List<PluginEntry>> = combine(registry.observePlugins(), available) { installed, availableManifests ->
        val installedById = installed.associateBy { it.id }
        (installed + availableManifests).distinctBy { it.id }.map { manifest ->
            PluginEntry(installedById[manifest.id] ?: manifest, installedById.containsKey(manifest.id))
        }.sortedWith(compareByDescending<PluginEntry> { it.installed }.thenBy { it.manifest.name.lowercase() })
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init { refreshAvailable() }

    fun refreshAvailable() = viewModelScope.launch {
        available.value = runCatching {
            sourceCatalog.availableSourcesAsync().filter { it.site.startsWith("https://") }.map { descriptor ->
                PluginManifest(
                    id = descriptor.id, name = descriptor.name, site = descriptor.site,
                    lang = descriptor.lang, version = descriptor.version, url = descriptor.site,
                    iconUrl = descriptor.iconUrl, hasSettings = descriptor.hasSettings,
                )
            }
        }.getOrDefault(emptyList())
    }

    fun install(manifest: PluginManifest) = viewModelScope.launch {
        // Metadata only: customJS/customCSS are intentionally never evaluated.
        registry.savePlugin(manifest.copy(enabled = true))
    }

    fun setEnabled(id: String, enabled: Boolean) = viewModelScope.launch { registry.setEnabled(id, enabled) }
    fun delete(id: String) = viewModelScope.launch { registry.deletePlugin(id) }
}
