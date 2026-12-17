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
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import java.net.URLEncoder
import kotlin.time.Duration.Companion.minutes
import kotlin.time.TimeMark
import kotlin.time.TimeSource

/**
 * Typed declarative JSON endpoint adapter for SoraReader Native.
 *
 * This adapter reads static HTTPS endpoints from a [JsonSourceManifest] and maps
 * them to [SourceCatalog]. It deliberately does NOT execute JavaScript, customJS,
 * customCSS, or any plugin code. Cloudflare/Turnstile challenges are surfaced as
 * [SourceVerificationRequired] for manual browser verification.
 *
 * Supported endpoint templates use {q} for query and {page} for pagination. Novel
 * and content endpoints use {url} for the full chapter/novel URL.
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
    private val loadLock = Mutex()
    private var cachedManifest: Pair<TimeMark, JsonSourceManifest>? = null

    private val MAX_BODY_CHARS = 5_000_000

    private suspend fun resolvedManifest(): JsonSourceManifest = loadLock.withLock {
        cachedManifest?.let { (loadedAt, m) ->
            if (loadedAt.elapsedNow() < 1.minutes) return@withLock m
        }
        cachedManifest = TimeSource.Monotonic.markNow() to manifest
        manifest
    }

    private suspend fun fetchText(url: String): String? {
        val uri = httpsSourceUrl(url) ?: return null
        val response = client.get(uri.toASCIIString())
        val body = response.bodyAsText()
        if (isChallengeResponse(response.status.value, body, response.headers["cf-mitigated"])) {
            throw SourceVerificationRequired(uri.toASCIIString())
        }
        check(response.status.isSuccess()) { "Endpoint request failed (HTTP ${response.status.value})" }
        return body.take(MAX_BODY_CHARS)
    }

    private suspend fun fetchPayload(path: String?): JsonSourcePayload? {
        val url = resolveUrl(path ?: "") ?: return null
        val body = fetchText(url) ?: return null
        return try {
            json.decodeFromString(body)
        } catch (e: Exception) {
            null
        }
    }

    private fun resolveUrl(path: String): String? {
        val base = manifest.manifestUrl.takeIf { it.isNotBlank() } ?: manifest.site
        val baseUri = httpsSourceUrl(base) ?: return null
        val resolved = baseUri.resolve(path)
        return httpsSourceUrl(resolved.toASCIIString())?.toASCIIString()
    }

    private fun endpointUrl(template: String?, query: String, page: Int): String? {
        if (template.isNullOrBlank()) return null
        val encoded = URLEncoder.encode(query, "UTF-8")
        return template
            .replace("{q}", encoded)
            .replace("{page}", page.toString())
            .let { resolveUrl(it) }
    }

    private fun singleUrl(template: String?, target: String): String? {
        if (template.isNullOrBlank()) return null
        return template
            .replace("{url}", target)
            .let { resolveUrl(it) }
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
        val manifest = resolvedManifest()
        val template = if (query.trim().isNotBlank()) manifest.endpoints?.search else manifest.endpoints?.browse
        val url = endpointUrl(template, query, page)
        val payload = fetchPayload(url) ?: return emptyList()
        val q = query.trim().lowercase()
        return payload.novels
            .filter { q.isEmpty() || it.title.lowercase().contains(q) || it.author.lowercase().contains(q) }
            .map { it.toDomain(id) }
    }

    override suspend fun fetchNovelDetails(sourceId: String, novelUrl: String): SourceNovel {
        if (sourceId != id) error("Unknown source: $sourceId")
        val manifest = resolvedManifest()
        val template = manifest.endpoints?.novel ?: error("Novel endpoint not configured for $id")
        val url = singleUrl(template, novelUrl) ?: error("Invalid novel URL")
        val payload = fetchPayload(url) ?: error("Novel endpoint returned no payload")
        val n = payload.novels.firstOrNull { it.url == novelUrl } ?: error("Novel not found: $novelUrl")
        val chapters = n.chapters.mapIndexed { i, c -> c.toDomain(0, i) }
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
            chapters = chapters,
        )
    }

    override suspend fun fetchChapters(sourceId: String, novelUrl: String): List<Chapter> =
        fetchNovelDetails(sourceId, novelUrl).chapters

    override suspend fun fetchChapterContent(sourceId: String, chapterUrl: String): ChapterContent {
        if (sourceId != id) error("Unknown source: $sourceId")
        val manifest = resolvedManifest()
        val template = manifest.endpoints?.content ?: error("Content endpoint not configured for $id")
        val url = singleUrl(template, chapterUrl) ?: error("Invalid chapter URL")
        val body = fetchText(url) ?: error("Content endpoint returned no data")
        val content = try {
            json.decodeFromString<JsonChapterContentPayload>(body)
        } catch (e: Exception) {
            JsonChapterContentPayload(title = "", content = listOf(body))
        }
        return ChapterContent(
            chapterId = chapterUrl.hashCode().toLong(),
            title = content.title.ifEmpty { "Chapter" },
            paragraphs = content.content.ifEmpty { listOf("No content.") },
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
}

@Serializable
data class JsonChapterContentPayload(
    val title: String = "",
    @SerialName("content") val content: List<String> = emptyList(),
    val paragraphs: List<String> = emptyList(),
)
