package app.sorareader.data.source.json

import kotlinx.serialization.Serializable

/**
 * Declarative native source manifest for SoraReader Native.
 *
 * This is intentionally NOT the legacy JavaScript plugin runtime.
 * - No customJS/customCSS evaluation.
 * - No Cloudflare/CDP automation.
 * - All URLs must be HTTPS.
 * - Endpoints are static HTTPS paths; no executable rules.
 *
 * Supported manifest contract (single JSON file):
 *
 * {
 *   "id": "example-com",
 *   "name": "Example Source",
 *   "lang": "en",
 *   "version": "1.0.0",
 *   "site": "https://example.com",
 *   "manifestUrl": "https://example.com/manifest.json",
 *   "endpoints": {
 *     "browse": "/api/browse?q={q}&page={page}",
 *     "search": "/api/search?q={q}&page={page}",
 *     "novel": "/api/novel?url={url}",
 *     "chapters": "/api/chapters?novelUrl={novelUrl}&page={page}",
 *     "content": "/api/content?url={url}"
 *   }
 * }
 *
 * If `endpoints` is absent, the repository URL itself must return a complete
 * JSON payload with `id`, `name`, and `novels[]` (legacy adapter path).
 */
@Serializable
data class JsonSourceManifest(
    val id: String,
    val name: String,
    val lang: String = "en",
    val version: String = "1.0.0",
    val site: String = "",
    val manifestUrl: String = "",
    val endpoints: JsonSourceEndpoints? = null,
    val hasSettings: Boolean = false,
)

@Serializable
data class JsonSourceEndpoints(
    val browse: String? = null,
    val search: String? = null,
    val novel: String? = null,
    val chapters: String? = null,
    val content: String? = null,
)
