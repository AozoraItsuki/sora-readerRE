package app.sorareader.data.source.json

import app.sorareader.domain.model.Chapter
import app.sorareader.domain.model.ChapterContent
import app.sorareader.domain.model.Novel
import app.sorareader.domain.model.NovelStatus
import app.sorareader.domain.model.SourceDescriptor
import app.sorareader.domain.model.SourceNovel
import app.sorareader.domain.repository.SourceCatalog
import app.sorareader.domain.repository.SourceVerificationRequired
import app.sorareader.domain.repository.httpsSourceUrl
import app.sorareader.domain.repository.isChallengeResponse
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.isSuccess
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.time.Duration.Companion.minutes
import kotlin.time.TimeMark
import kotlin.time.TimeSource

class RemoteJsonSourceCatalog(
    private val client: HttpClient,
    private val manifestUrl: String,
    private val json: Json = Json { ignoreUnknownKeys = true },
) : SourceCatalog {
    private val loadLock = Mutex()
    private var cached: Pair<TimeMark, JsonSourcePayload>? = null
    private var resolvedId: String? = null

    private suspend fun load(): JsonSourcePayload = loadLock.withLock {
        cached?.let { (loadedAt, payload) ->
            if (loadedAt.elapsedNow() < 1.minutes) return@withLock payload
        }
        val url = httpsSourceUrl(manifestUrl) ?: error("Source repository requires a valid HTTPS URL")
        val response = client.get(url.toASCIIString())
        val body = response.bodyAsText()
        if (isChallengeResponse(response.status.value, body, response.headers["cf-mitigated"])) {
            throw SourceVerificationRequired(url.toASCIIString())
        }
        check(response.status.isSuccess()) { "Source request failed (HTTP ${response.status.value})" }
        val payload = json.decodeFromString<JsonSourcePayload>(body)
        // Prefer the stable manifest id from the payload; fall back to the manifest URL hash.
        resolvedId = payload.id.ifBlank { manifestUrl.hashCode().toString() }
        cached = TimeSource.Monotonic.markNow() to payload
        payload
    }

    override fun availableSources(): List<SourceDescriptor> {
        val sourceId = resolvedId ?: manifestUrl.hashCode().toString()
        return listOf(
            SourceDescriptor(id = sourceId, name = "JSON: $manifestUrl", lang = "multi", site = manifestUrl, isInstalled = true)
        )
    }

    override suspend fun browse(sourceId: String, query: String, page: Int): List<Novel> {
        if (page != 1) return emptyList()
        val payload = load()
        val q = query.trim().lowercase()
        val sourceId2 = resolvedId ?: manifestUrl.hashCode().toString()
        return payload.novels.filter { q.isBlank() || it.title.lowercase().contains(q) || it.author.lowercase().contains(q) }.map { it.toDomain(sourceId2) }
    }

    override suspend fun fetchNovelDetails(sourceId: String, novelUrl: String): SourceNovel {
        val payload = load()
        val n = payload.novels.first { it.url == novelUrl }
        val chapters = n.chapters.mapIndexed { i, c -> c.toDomain(0, i) }
        val sourceId2 = resolvedId ?: manifestUrl.hashCode().toString()
        return SourceNovel(sourceId = sourceId2, url = n.url, title = n.title, author = n.author, artist = n.artist, coverUrl = n.coverUrl, description = n.description, status = runCatching { NovelStatus.valueOf(n.status.uppercase()) }.getOrDefault(NovelStatus.UNKNOWN), genres = n.genres, tags = n.tags, chapters = chapters)
    }

    override suspend fun fetchChapters(sourceId: String, novelUrl: String): List<Chapter> = fetchNovelDetails(sourceId, novelUrl).chapters
    override suspend fun fetchChapterContent(sourceId: String, chapterUrl: String): ChapterContent {
        val payload = load()
        val chapter = payload.novels.asSequence().flatMap { it.chapters.asSequence() }.first { it.url == chapterUrl }
        return ChapterContent(chapterId = chapter.url.hashCode().toLong(), title = chapter.title, paragraphs = chapter.content.ifEmpty { listOf("No content.") })
    }
}

@Serializable
data class JsonSourcePayload(
    val id: String,
    val name: String,
    val novels: List<JsonNovelPayload> = emptyList(),
)

@Serializable
data class JsonNovelPayload(
    val url: String, val title: String, val author: String = "", val artist: String = "",
    val coverUrl: String? = null, val description: String = "", val status: String = "UNKNOWN",
    val genres: List<String> = emptyList(), val tags: List<String> = emptyList(),
    val chapters: List<JsonChapterPayload> = emptyList(),
) { fun toDomain(sourceId: String) = Novel(sourceId = sourceId, url = url, title = title, author = author, artist = artist, coverUrl = coverUrl, description = description, status = runCatching { NovelStatus.valueOf(status.uppercase()) }.getOrDefault(NovelStatus.UNKNOWN), genres = genres, tags = tags) }

@Serializable
data class JsonChapterPayload(
    val url: String, val title: String, val number: Float = 0f, @SerialName("content") val content: List<String> = emptyList(),
) { fun toDomain(novelId: Long, index: Int) = Chapter(novelId = novelId, url = url, title = title, number = number, position = index) }
