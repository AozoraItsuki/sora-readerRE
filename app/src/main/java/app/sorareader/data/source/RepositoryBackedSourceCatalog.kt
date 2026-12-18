package app.sorareader.data.source

import app.sorareader.data.source.json.JsonSourceEndpointAdapter
import app.sorareader.data.source.json.JsonSourceEndpoints
import app.sorareader.data.source.json.JsonSourceManifest
import app.sorareader.data.source.json.RemoteJsonSourceCatalog
import app.sorareader.domain.model.Chapter
import app.sorareader.domain.model.ChapterContent
import app.sorareader.domain.model.Novel
import app.sorareader.domain.model.SourceDescriptor
import app.sorareader.domain.model.SourceNovel
import app.sorareader.domain.repository.PluginRegistryStore
import app.sorareader.domain.repository.RepositoryStore
import app.sorareader.domain.repository.SourceCatalog
import io.ktor.client.HttpClient
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.Json

class RepositoryBackedSourceCatalog(
    private val repositoryStore: RepositoryStore,
    private val client: HttpClient,
    private val json: Json = Json { ignoreUnknownKeys = true },
    private val builtIn: SourceCatalog = SimpleSourceCatalog(),
    private val pluginRegistryStore: PluginRegistryStore? = null,
) : SourceCatalog {
    private val remotes = mutableMapOf<String, RemoteJsonSourceCatalog>()
    private val adapters = mutableMapOf<String, JsonSourceEndpointAdapter>()

    private suspend fun delegates(): List<SourceCatalog> {
        val repos = repositoryStore.observeRepositories().first()
        val disabledSourceIds = pluginRegistryStore?.observePlugins()?.first().orEmpty()
            .asSequence()
            .filterNot { it.enabled }
            .map { it.id }
            .toSet()
        val urls = repos.map { it.url }.toSet()
        return synchronized(remotes) {
            remotes.keys.retainAll(urls)
            adapters.keys.retainAll(urls)
            val remoteCatalogs = repos.mapNotNull { repo ->
                if (!repo.enabled) return@mapNotNull null
                val manifestUrl = repo.manifestUrl.takeIf { it.isNotBlank() } ?: repo.url
                val endpoints = repo.endpointsJson.takeIf { it.isNotBlank() }?.let(::parseEndpoints)
                if (endpoints != null) {
                    adapters.getOrPut(repo.url) {
                        JsonSourceEndpointAdapter(
                            client,
                            JsonSourceManifest(
                                id = repo.url,
                                name = repo.url,
                                manifestUrl = manifestUrl,
                                endpoints = endpoints,
                            ),
                            json,
                        )
                    }
                } else {
                    remotes.getOrPut(repo.url) { RemoteJsonSourceCatalog(client, manifestUrl, json) }
                }
            }
            (listOf(builtIn) + remoteCatalogs).filterNot { catalog ->
                catalog.availableSources().any { source -> source.id in disabledSourceIds }
            }
        }
    }

    private fun parseEndpoints(text: String): JsonSourceEndpoints? =
        runCatching { json.decodeFromString(JsonSourceEndpoints.serializer(), text) }.getOrNull()

    override fun availableSources(): List<SourceDescriptor> = builtIn.availableSources()

    suspend fun availableSourcesAsync(): List<SourceDescriptor> =
        delegates().flatMap { it.availableSources() }.distinctBy { it.id }

    override suspend fun browse(sourceId: String, query: String, page: Int): List<Novel> =
        CompositeSourceCatalog(delegates()).browse(sourceId, query, page)

    override suspend fun fetchNovelDetails(sourceId: String, novelUrl: String): SourceNovel =
        CompositeSourceCatalog(delegates()).fetchNovelDetails(sourceId, novelUrl)

    override suspend fun fetchChapters(sourceId: String, novelUrl: String): List<Chapter> =
        CompositeSourceCatalog(delegates()).fetchChapters(sourceId, novelUrl)

    override suspend fun fetchChapterContent(sourceId: String, chapterUrl: String): ChapterContent =
        CompositeSourceCatalog(delegates()).fetchChapterContent(sourceId, chapterUrl)
}
