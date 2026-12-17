package app.sorareader.data.repository

import app.sorareader.data.local.db.SoraDatabase
import app.sorareader.data.local.entity.RepositoryEntity
import app.sorareader.data.local.entity.toDomain
import app.sorareader.data.local.entity.toEntity
import app.sorareader.domain.model.Repository
import app.sorareader.domain.repository.RepositoryStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class RepositoryStoreImpl(db: SoraDatabase) : RepositoryStore {
    private val dao = db.repositoryDao()
    override fun observeRepositories(): Flow<List<Repository>> = dao.observeAll().map { it.map { e -> e.toDomain() } }
    override suspend fun addRepository(url: String) {
        val trimmed = url.trim()
        require(trimmed.isNotBlank()) { "Repository URL is empty" }
        require(isValidHttpsUrl(trimmed)) { "Repository URL must be HTTPS" }
        dao.insert(RepositoryEntity(url = trimmed))
    }
    override suspend fun updateRepository(repo: Repository) {
        require(isValidHttpsUrl(repo.url)) { "Repository URL must be HTTPS" }
        dao.update(repo.toEntity())
    }
    override suspend fun deleteRepository(id: Long) { dao.delete(id) }
    override suspend fun snapshot(): List<Repository> = dao.getAll().map { it.toDomain() }
    override suspend fun restore(repositories: List<Repository>) {
        require(repositories.all { isValidHttpsUrl(it.url) }) { "All repository URLs must be HTTPS" }
        dao.clearAll()
        dao.insertAll(repositories.map { it.toEntity() })
    }
}

private fun isValidHttpsUrl(url: String): Boolean = runCatching {
    val uri = java.net.URI(url)
    uri.scheme.equals("https", ignoreCase = true) && !uri.host.isNullOrBlank() && uri.rawUserInfo == null
}.getOrDefault(false)
