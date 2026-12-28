package com.genius.snapscribe.data.worker

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.genius.snapscribe.SnapScribeApplication
import kotlinx.coroutines.flow.first

class GalleryIndexWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? SnapScribeApplication ?: return Result.failure()
        val container = app.container
        val scanner = container.galleryScanner ?: return Result.success()

        return runCatching {
            val settings = container.settingsRepository.settings.first()
            scanner.scanNewImages(enabledFolders = settings.indexedFolders)
            Result.success()
        }.getOrElse {
            if (it is kotlinx.coroutines.CancellationException) throw it
            if (runAttemptCount < 2) Result.retry() else Result.failure()
        }
    }
}
