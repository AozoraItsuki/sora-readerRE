package app.sorareader.data.source.json

import app.sorareader.domain.model.Chapter
import app.sorareader.domain.model.ChapterContent
import app.sorareader.domain.model.Novel
import app.sorareader.domain.model.NovelStatus
import app.sorareader.domain.model.SourceDescriptor
import app.sorareader.domain.model.SourceNovel
import app.sorareader.domain.repository.SourceCatalog
import app.sorareader.domain.repository.SourceVerificationRequired
import app.sorareader.domain.repository.isChallengeResponse
import app.sorareader.domain.repository.httpsSourceUrl
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.isSuccess
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import java.net.URLEncoder

/**
 * Typed declarative JSON endpoint adapter for SoraReader Native.
 *
 * This adapter reads static HTTPS endpoints from a [JsonSourceManifest] and maps
 * them to [SourceCatalog]. It deliberately does NOT execute JavaScript, customJS,
 * customCSS, or any plugin code. Cloudflare/Turnstile challenges are surfaced as
 * [SourceVerificationRequired] for manual browser verification.
 *
 * Supported endpoint templates use {q} for query and {page} for pagination. Novel,
 * chapters and content endpoints use {url} for the target URL.
 *
 * Backward compatible: if a repository returns a complete JsonSourcePayload at the
 * manifest URL, RemoteJsonSourceCatalog handles it instead.
 */
class JsonSourceEndpointAdapter(
    private val client: HttpClient,
    private val manifest: JsonSourceManifest,
    private val json: Json = Json { ignoreUnknownKeys = true },
) : SourceCatalog {
    private val id = manifest.id
    private val base = manifest.manifestUrl.takeIf { it.isNotBlank() } ?: manifest.site

    private suspend fun fetchText(url: String): String {
        val uri = httpsSourceUrl(url) ?: error("Source endpoint requires a valid HTTPS URL")
        val response = client.get(uri.toASCIIString())
        val body = response.bodyAsText()
        if (isChallengeResponse(response.status.value, body, response.headers["cf-mitigated"])) {
            throw SourceVerificationRequired(uri.toASCIIString())
        }
        check(response.status.isSuccess()) { "Endpoint request failed (HTTP ${response.status.value})" }
        return body.take(MAX_BODY_CHARS)
    }

    private fun resolve(template: String?, values: Map<String, String>): String? {
        if (template == null || template.isBlank()) return null
        var url: String = template
        values.forEach { (key, value) -> url = url.replace("{$key}", value) }
        return resolveSourceUrl(base, url)
    }

    private suspend fun fetchPayload(url: String?): JsonSourcePayload? {
        if (url == null) return null
        val body = fetchText(url)
        return runCatching { json.decodeFromString<JsonSourcePayload>(body) }.getOrNull()
    }

    override fun availableSources(): List<SourceDescriptor> = listOf(
        SourceDescriptor(
            id = id,
            name = manifest.name,
            lang = manifest.lang,
            version = manifest.version,
            site = manifest.site,
            iconUrl = null,
            hasSettings = manifest.hasSettings,
            isInstalled = true,
        )
    )

    override suspend fun browse(sourceId: String, query: String, page: Int): List<Novel> {
        if (sourceId != id || page < 1) return emptyList()
        val q = query.trim()
        val searchTemplate = manifest.endpoints?.search
        val usedSearch = q.isNotBlank() && searchTemplate != null
        val template = if (usedSearch) searchTemplate else manifest.endpoints?.browse
        val url = resolve(
            template,
            mapOf("q" to URLEncoder.encode(q, "UTF-8"), "page" to page.toString()),
        ) ?: return emptyList()
        val payload = fetchPayload(url) ?: return emptyList()
        // Trust server-side search; filter locally only for the plain browse endpoint.
        val novels = if (usedSearch) payload.novels else payload.novels.filter {
            q.isEmpty() || it.title.lowercase().contains(q.lowercase()) || it.author.lowercase().contains(q.lowercase())
        }
        return novels.map { it.toDomain(id) }
    }

    override suspend fun fetchNovelDetails(sourceId: String, novelUrl: String): SourceNovel {
        if (sourceId != id) error("Unknown source: $sourceId")
        val url = resolve(manifest.endpoints?.novel, mapOf("url" to novelUrl))
            ?: error("Novel endpoint not configured for $id")
        val payload = fetchPayload(url) ?: error("Novel endpoint returned no payload")
        val n = payload.novels.firstOrNull { it.url == novelUrl } ?: payload.novels.firstOrNull()
            ?: error("Novel not found: $novelUrl")
        return SourceNovel(
            sourceId = id,
            url = n.url,
            title = n.title,
            author = n.author,
            artist = n.artist,
            coverUrl = n.coverUrl,
            description = n.description,
            status = runCatching { NovelStatus.valueOf(n.status.uppercase()) }.getOrDefault(NovelStatus.UNKNOWN),
            genres = n.genres,
            tags = n.tags,
            chapters = n.chapters.mapIndexed { i, c -> c.toDomain(0, i) },
        )
    }

    override suspend fun fetchChapters(sourceId: String, novelUrl: String): List<Chapter> {
        if (sourceId != id) return emptyList()
        val url = resolve(
            manifest.endpoints?.chapters,
            mapOf("url" to novelUrl, "novelUrl" to novelUrl, "page" to "1"),
        )
        if (url != null) {
            val payload = fetchPayload(url)
            if (payload != null) {
                val chapters = payload.novels.firstOrNull()?.chapters
                    ?: payload.novels.flatMap { it.chapters }
                if (chapters.isNotEmpty()) return chapters.mapIndexed { i, c -> c.toDomain(0, i) }
            }
        }
        return fetchNovelDetails(sourceId, novelUrl).chapters
    }

    override suspend fun fetchChapterContent(sourceId: String, chapterUrl: String): ChapterContent {
        if (sourceId != id) error("Unknown source: $sourceId")
        val url = resolve(manifest.endpoints?.content, mapOf("url" to chapterUrl))
            ?: error("Content endpoint not configured for $id")
        val body = fetchText(url)
        val payload = runCatching { json.decodeFromString<JsonChapterContentPayload>(body) }.getOrNull()
        val paragraphs = payload?.content.orEmpty().ifEmpty { payload?.paragraphs.orEmpty() }
            .ifEmpty { listOf(body) }
        return ChapterContent(
            chapterId = chapterUrl.hashCode().toLong(),
            title = payload?.title?.ifEmpty { null } ?: "Chapter",
            paragraphs = paragraphs,
        )
    }

    private fun JsonNovelPayload.toDomain(sourceId: String): Novel = Novel(
        sourceId = sourceId,
        url = url,
        title = title,
        author = author,
        artist = artist,
        coverUrl = coverUrl,
        description = description,
        status = runCatching { NovelStatus.valueOf(status.uppercase()) }.getOrDefault(NovelStatus.UNKNOWN),
        genres = genres,
        tags = tags,
    )

    private companion object {
        const val MAX_BODY_CHARS = 5_000_000
    }
}

@Serializable
data class JsonChapterContentPayload(
    val title: String = "",
    @SerialName("content") val content: List<String> = emptyList(),
    val paragraphs: List<String> = emptyList(),
)
