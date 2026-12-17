package app.sorareader.di

import android.content.Context
import androidx.room.Room
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import app.sorareader.data.download.SimpleDownloadManager
import app.sorareader.data.backup.JsonBackupRepository
import app.sorareader.data.local.db.SoraDatabase
import app.sorareader.data.repository.RepositoryStoreImpl
import app.sorareader.data.plugin.PluginRegistryStoreImpl
import app.sorareader.data.repository.RoomNovelRepository
import app.sorareader.data.settings.AppSettingsStore
import app.sorareader.data.source.RepositoryBackedSourceCatalog
import app.sorareader.data.source.SimpleSourceCatalog
import app.sorareader.domain.repository.DownloadManager
import app.sorareader.domain.repository.NovelRepository
import app.sorareader.domain.repository.RepositoryStore
import app.sorareader.domain.repository.SourceCatalog
import app.sorareader.domain.repository.PluginRegistryStore
import app.sorareader.domain.repository.BackupRepository
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json

class AppContainer(context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val json = Json { ignoreUnknownKeys = true }
    val httpClient = HttpClient(OkHttp) { install(ContentNegotiation) { json(json) } }

    private val migration2To3 = object : Migration(2, 3) {
        override fun migrate(database: SupportSQLiteDatabase) {
            database.execSQL("""
                CREATE TABLE IF NOT EXISTS plugin_manifests (
                    id TEXT NOT NULL PRIMARY KEY,
                    name TEXT NOT NULL,
                    site TEXT NOT NULL,
                    lang TEXT NOT NULL,
                    version TEXT NOT NULL,
                    manifestUrl TEXT NOT NULL,
                    iconUrl TEXT,
                    hasSettings INTEGER NOT NULL,
                    enabled INTEGER NOT NULL
                )
            """.trimIndent())
        }
    }

    private val migration3To4 = object : Migration(3, 4) {
        override fun migrate(database: SupportSQLiteDatabase) {
            database.execSQL("ALTER TABLE plugin_manifests ADD COLUMN endpointsJson TEXT NOT NULL DEFAULT ''")
        }
    }

    private val migration4To5 = object : Migration(4, 5) {
        override fun migrate(database: SupportSQLiteDatabase) {
            database.execSQL("ALTER TABLE repositories ADD COLUMN manifestUrl TEXT NOT NULL DEFAULT ''")
            database.execSQL("ALTER TABLE repositories ADD COLUMN endpointsJson TEXT NOT NULL DEFAULT ''")
        }
    }

    val database: SoraDatabase = Room.databaseBuilder(
        context.applicationContext,
        SoraDatabase::class.java,
        "sora-reader.db",
    ).addMigrations(migration2To3, migration3To4, migration4To5).build()

    val novelRepository: NovelRepository = RoomNovelRepository(database)
    val repositoryStore: RepositoryStore = RepositoryStoreImpl(database)
    val pluginRegistryStore: PluginRegistryStore = PluginRegistryStoreImpl(database)
    val repositoryBackedSourceCatalog = RepositoryBackedSourceCatalog(
        repositoryStore,
        httpClient,
        json,
        SimpleSourceCatalog(),
        pluginRegistryStore,
    )
    val sourceCatalog: SourceCatalog = repositoryBackedSourceCatalog
    val settings: AppSettingsStore = AppSettingsStore(context.applicationContext)
    val backupRepository: BackupRepository = JsonBackupRepository(novelRepository, repositoryStore, settings, json)
    val downloadManager: DownloadManager = SimpleDownloadManager(context.applicationContext)

    init {
        scope.launch { database.categoryDao().ensureDefault() }
    }
}
