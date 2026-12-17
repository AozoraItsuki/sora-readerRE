package app.sorareader.data.plugin

import app.sorareader.data.local.db.SoraDatabase
import app.sorareader.data.local.entity.toDomain
import app.sorareader.data.local.entity.toEntity
import app.sorareader.domain.model.PluginManifest
import app.sorareader.domain.repository.PluginRegistryStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class PluginRegistryStoreImpl(db: SoraDatabase) : PluginRegistryStore {
    private val dao = db.pluginManifestDao()

    override fun observePlugins(): Flow<List<PluginManifest>> =
        dao.observeAll().map { entries -> entries.map { it.toDomain() } }

    override suspend fun savePlugin(plugin: PluginManifest) = dao.upsert(plugin.toEntity())
    override suspend fun setEnabled(id: String, enabled: Boolean) = dao.setEnabled(id, enabled)
    override suspend fun deletePlugin(id: String) = dao.delete(id)
}
