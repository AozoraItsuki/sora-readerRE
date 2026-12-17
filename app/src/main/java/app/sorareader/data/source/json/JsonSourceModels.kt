package app.sorareader.data.source.json

import kotlinx.serialization.Serializable

/**
 * Declarative source metadata. This is intentionally not the old JS plugin
 * runtime. RemoteJsonSourceCatalog currently consumes a complete payload at
 * the repository URL; endpoint fields are reserved until a typed endpoint
 * adapter is added and must not be treated as executable/plugin rules.
 */
@Serializable
data class JsonSourceManifest(
    val id: String,
    val name: String,
    val lang: String = "en",
    val version: String = "1.0.0",
    val site: String = "",
    val endpoints: JsonSourceEndpoints? = null,
)

@Serializable
data class JsonSourceEndpoints(
    val browse: String? = null,
    val search: String? = null,
    val novel: String? = null,
    val chapters: String? = null,
    val content: String? = null,
)
