package app.sorareader.data.download

import android.content.Context
import androidx.work.Constraints
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkInfo
import app.sorareader.domain.model.Chapter
import app.sorareader.domain.model.DownloadTask
import app.sorareader.domain.model.Novel
import app.sorareader.domain.repository.DownloadManager
import androidx.work.getWorkInfosByTagFlow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class SimpleDownloadManager(private val context: Context) : DownloadManager {
    private val workManager = WorkManager.getInstance(context)

    override fun observeQueue(): Flow<List<DownloadTask>> = workManager
        .getWorkInfosByTagFlow("chapter-download")
        .map { infos -> infos.mapNotNull { it.toDownloadTask() }.sortedBy { it.id } }
    override suspend fun enqueue(novel: Novel, chapters: List<Chapter>) {
        val wm = WorkManager.getInstance(context)
        chapters.forEach { chapter ->
            // A chapter has one durable WorkManager identity. KEEP prevents duplicate
            // queue entries when the user taps download more than once.
            val id = "chapter-${chapter.id}"
            val req = OneTimeWorkRequestBuilder<DownloadChapterWorker>()
                .setInputData(Data.Builder()
                    .putLong("chapterId", chapter.id)
                    .putLong("novelId", novel.id)
                    .putString("taskId", id)
                    .putString("novelTitle", novel.title)
                    .putString("chapterTitle", chapter.title)
                    .build())
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(androidx.work.BackoffPolicy.EXPONENTIAL, 30, java.util.concurrent.TimeUnit.SECONDS)
                .addTag("chapter-download")
                .addTag("download-$id")
                .build()
            wm.enqueueUniqueWork("download-$id", ExistingWorkPolicy.KEEP, req)
        }
    }
    override suspend fun cancel(taskId: String) {
        workManager.cancelUniqueWork("download-$taskId")
    }
    override suspend fun cancelAll() { workManager.cancelAllWorkByTag("chapter-download") }
}

private fun WorkInfo.toDownloadTask(): DownloadTask? {
    val taskId = inputData.getString("taskId") ?: return null
    val status = when (state) {
        WorkInfo.State.ENQUEUED, WorkInfo.State.BLOCKED -> DownloadStatus.QUEUED
        WorkInfo.State.RUNNING -> DownloadStatus.RUNNING
        WorkInfo.State.SUCCEEDED -> DownloadStatus.COMPLETED
        WorkInfo.State.FAILED -> DownloadStatus.FAILED
        WorkInfo.State.CANCELLED -> DownloadStatus.CANCELLED
    }
    return DownloadTask(
        id = taskId,
        chapterId = inputData.getLong("chapterId", 0L),
        novelId = inputData.getLong("novelId", 0L),
        novelTitle = inputData.getString("novelTitle").orEmpty(),
        chapterTitle = inputData.getString("chapterTitle").orEmpty(),
        status = status,
        progress = if (status == DownloadStatus.COMPLETED) 1f else 0f,
        error = if (status == DownloadStatus.FAILED) outputData.getString("error") else null,
    )
}
