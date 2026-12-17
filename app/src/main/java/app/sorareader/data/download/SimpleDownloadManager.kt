package app.sorareader.data.download

import android.content.Context
import android.net.Uri
import androidx.lifecycle.Observer
import androidx.work.Constraints
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import app.sorareader.domain.model.DownloadStatus
import app.sorareader.domain.model.DownloadTask
import app.sorareader.domain.model.Novel
import app.sorareader.domain.model.Chapter
import app.sorareader.domain.repository.DownloadManager
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

class SimpleDownloadManager(context: Context) : DownloadManager {
    private val workManager = WorkManager.getInstance(context.applicationContext)

    override fun observeQueue(): Flow<List<DownloadTask>> = callbackFlow {
        val liveData = workManager.getWorkInfosByTagLiveData(QUEUE_TAG)
        val observer = Observer<List<WorkInfo>> { infos ->
            trySend(infos.mapNotNull { it.toDownloadTask() }.sortedBy { it.id })
        }
        liveData.observeForever(observer)
        awaitClose { liveData.removeObserver(observer) }
    }

    override suspend fun enqueue(novel: Novel, chapters: List<Chapter>) {
        chapters.forEach { chapter ->
            val id = "chapter-${chapter.id}"
            val request = OneTimeWorkRequestBuilder<DownloadChapterWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(androidx.work.BackoffPolicy.EXPONENTIAL, 30, java.util.concurrent.TimeUnit.SECONDS)
                .addTag(QUEUE_TAG)
                .addTag("download-$id")
                .addTag(tag(TASK_TAG, id))
                .addTag(tag(CHAPTER_TAG, chapter.id.toString()))
                .addTag(tag(NOVEL_TAG, novel.id.toString()))
                .addTag(tag(NOVEL_TITLE_TAG, novel.title))
                .addTag(tag(CHAPTER_TITLE_TAG, chapter.title))
                .setInputData(Data.Builder()
                    .putLong("chapterId", chapter.id)
                    .putLong("novelId", novel.id)
                    .putString("taskId", id)
                    .build())
                .build()
            workManager.enqueueUniqueWork("download-$id", ExistingWorkPolicy.KEEP, request)
        }
    }

    override suspend fun cancel(taskId: String) {
        workManager.cancelUniqueWork("download-$taskId")
    }

    override suspend fun cancelAll() {
        workManager.cancelAllWorkByTag(QUEUE_TAG)
    }

    private companion object {
        const val QUEUE_TAG = "chapter-download"
        const val TASK_TAG = "task"
        const val CHAPTER_TAG = "chapter"
        const val NOVEL_TAG = "novel"
        const val NOVEL_TITLE_TAG = "novel-title"
        const val CHAPTER_TITLE_TAG = "chapter-title"

        fun tag(prefix: String, value: String): String = "$prefix:${Uri.encode(value)}"
    }
}

private fun WorkInfo.toDownloadTask(): DownloadTask? {
    val taskId = tagValue("task") ?: return null
    val status = when (state) {
        WorkInfo.State.ENQUEUED, WorkInfo.State.BLOCKED -> DownloadStatus.QUEUED
        WorkInfo.State.RUNNING -> DownloadStatus.RUNNING
        WorkInfo.State.SUCCEEDED -> DownloadStatus.COMPLETED
        WorkInfo.State.FAILED -> DownloadStatus.FAILED
        WorkInfo.State.CANCELLED -> DownloadStatus.CANCELLED
    }
    return DownloadTask(
        id = taskId,
        chapterId = tagValue("chapter")?.toLongOrNull() ?: 0L,
        novelId = tagValue("novel")?.toLongOrNull() ?: 0L,
        novelTitle = tagValue("novel-title").orEmpty(),
        chapterTitle = tagValue("chapter-title").orEmpty(),
        status = status,
        progress = if (status == DownloadStatus.COMPLETED) 1f else 0f,
        error = if (status == DownloadStatus.FAILED) outputData.getString("error") else null,
    )
}

private fun WorkInfo.tagValue(prefix: String): String? = tags
    .firstOrNull { it.startsWith("$prefix:") }
    ?.substringAfter(':')
    ?.let { Uri.decode(it) }
