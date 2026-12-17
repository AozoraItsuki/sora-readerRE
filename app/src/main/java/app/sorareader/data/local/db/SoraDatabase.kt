package app.sorareader.data.local.db

import androidx.room.Database
import androidx.room.RoomDatabase
import app.sorareader.data.local.dao.CategoryDao
import app.sorareader.data.local.dao.ChapterDao
import app.sorareader.data.local.dao.HistoryDao
import app.sorareader.data.local.dao.NovelDao
import app.sorareader.data.local.dao.RepositoryDao
import app.sorareader.data.local.dao.PluginManifestDao
import app.sorareader.data.local.entity.CategoryEntity
import app.sorareader.data.local.entity.ChapterEntity
import app.sorareader.data.local.entity.NovelCategoryEntity
import app.sorareader.data.local.entity.NovelEntity
import app.sorareader.data.local.entity.ReadingHistoryEntity
import app.sorareader.data.local.entity.RepositoryEntity
import app.sorareader.data.local.entity.PluginManifestEntity

@Database(
    entities = [
        NovelEntity::class, ChapterEntity::class, CategoryEntity::class,
        NovelCategoryEntity::class, RepositoryEntity::class, PluginManifestEntity::class, ReadingHistoryEntity::class,
    ],
    version = 3,
    // No Room schema JSON is committed in this repo, so exporting schemas would
    // only create untracked files (the KSP schemaLocation arg was removed too).
    // Registry storage is added with an explicit 2-to-3 migration below; future
    // schema changes should likewise fail loudly unless they have a migration.
    exportSchema = false,
)
abstract class SoraDatabase : RoomDatabase() {
    abstract fun novelDao(): NovelDao
    abstract fun chapterDao(): ChapterDao
    abstract fun categoryDao(): CategoryDao
    abstract fun repositoryDao(): RepositoryDao
    abstract fun pluginManifestDao(): PluginManifestDao
    abstract fun historyDao(): HistoryDao
}
