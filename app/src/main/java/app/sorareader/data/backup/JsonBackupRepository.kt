package app.sorareader.data.backup

import app.sorareader.data.settings.AppSettingsStore
import app.sorareader.domain.model.BackupDocument
import app.sorareader.domain.model.NovelBackup
import app.sorareader.domain.repository.BackupRepository
import app.sorareader.domain.repository.LibrarySnapshot
import app.sorareader.domain.repository.NovelRepository
import app.sorareader.domain.repository.RepositoryStore
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.net.URI

/** Versioned JSON backup of user-owned library, sources, and preferences. */
class JsonBackupRepository(
    private val novels: NovelRepository,
    private val repositories: RepositoryStore,
    private val settings: AppSettingsStore,
    private val json: Json = Json { prettyPrint = true; ignoreUnknownKeys = false },
) : BackupRepository {
    override suspend fun exportJson(): String {
        val library = novels.snapshot()
        return json.encodeToString(BackupDocument(
            exportedAt = System.currentTimeMillis(),
            novels = library.novels.map { novel -> NovelBackup(novel, library.chapters.filter { it.novelId == novel.id }) },
            categories = library.categories,
            novelCategories = library.novelCategories,
            repositories = repositories.snapshot(),
            settings = settings.snapshot(),
        ))
    }

    override suspend fun importJson(text: String) {
        require(text.length <= 20 * 1024 * 1024) { "Backup is too large" }
        val document = json.decodeFromString<BackupDocument>(text)
        require(document.schemaVersion == 1) { "Unsupported backup schema version ${document.schemaVersion}" }
        require(document.exportedAt > 0L) { "Invalid backup timestamp" }
        val novelIds = document.novels.map { it.novel.id }
        require(novelIds.all { it > 0L }) { "Invalid novel IDs" }
        require(novelIds.size == novelIds.toSet().size) { "Duplicate novel IDs" }
        val categoryIds = document.categories.map { it.id }
        require(categoryIds.all { it > 0L }) { "Invalid category IDs" }
        require(categoryIds.size == categoryIds.toSet().size) { "Duplicate category IDs" }
        val chapterIds = document.novels.flatMap { it.chapters }.map { it.id }
        require(chapterIds.all { it > 0L }) { "Invalid chapter IDs" }
        require(chapterIds.size == chapterIds.toSet().size) { "Duplicate chapter IDs" }
        require(document.novels.all { backup ->
            backup.chapters.all { it.novelId == backup.novel.id }
        }) { "Invalid chapter references" }
        require(document.novelCategories.all { it.novelId in novelIds && it.categoryId in categoryIds }) {
            "Invalid category references"
        }
        require(document.repositories.map { it.url }.let { urls -> urls.size == urls.toSet().size }) {
            "Duplicate repository URLs"
        }
        val repositoryIds = document.repositories.map { it.id }
        require(repositoryIds.all { it > 0L }) { "Invalid repository IDs" }
        require(repositoryIds.size == repositoryIds.toSet().size) { "Duplicate repository IDs" }
        require(document.repositories.all { repositoryUrl(it.url) != null }) { "Repositories must use valid HTTPS URLs" }
        val novelsInBackup = document.novels.map { it.novel }
        val chaptersInBackup = document.novels.flatMap { it.chapters }
        novels.restore(LibrarySnapshot(novelsInBackup, chaptersInBackup, document.categories, document.novelCategories))
        repositories.restore(document.repositories)
        document.settings?.let { settings.restore(it) }
    }

    private fun repositoryUrl(value: String): URI? = runCatching { URI(value) }.getOrNull()?.takeIf {
        it.scheme.equals("https", ignoreCase = true) && !it.host.isNullOrBlank() && it.rawUserInfo == null
    }
}
