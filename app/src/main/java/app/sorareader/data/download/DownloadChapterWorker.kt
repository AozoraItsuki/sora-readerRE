package app.sorareader.data.download

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import app.sorareader.SoraReaderApp
import app.sorareader.domain.repository.SourceVerificationRequired
import kotlinx.coroutines.CancellationException
import androidx.work.workDataOf
import java.nio.file.Files
import java.nio.file.StandardCopyOption

class DownloadChapterWorker(appContext: Context, params: WorkerParameters) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val taskId = inputData.getString("taskId") ?: return Result.failure()
        val chapterId = inputData.getLong("chapterId", -1L)
        val novelId = inputData.getLong("novelId", -1L)
        if (chapterId <= 0 || novelId <= 0) return Result.failure()
        val app = applicationContext as? SoraReaderApp ?: return Result.failure()
        return runCatching {
            val repo = app.container.novelRepository
            val chapter = repo.getChapterById(chapterId) ?: error("Chapter missing")
            val novel = repo.getNovelById(novelId) ?: error("Novel missing")
            val content = app.container.sourceCatalog.fetchChapterContent(novel.sourceId, chapter.url)
            val dir = java.io.File(applicationContext.filesDir, "downloads/$novelId").also { it.mkdirs() }
            val file = java.io.File(dir, "$chapterId.txt")
            val temp = java.io.File.createTempFile("$chapterId-", ".txt.tmp", dir)
            temp.writeText(content.paragraphs.joinToString("\n\n"))
            runCatching {
                Files.move(temp.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
            }.getOrElse { error ->
                temp.delete()
                throw error
            }
            repo.markChapterDownloaded(chapterId, true, file.absolutePath)
            Result.success()
        }.getOrElse {
            if (it is CancellationException) throw it
            if (it is SourceVerificationRequired || runAttemptCount >= 2) {
                Result.failure(workDataOf("error" to (it.message ?: "Download failed")))
            } else {
                Result.retry()
            }
        }
    }
}
