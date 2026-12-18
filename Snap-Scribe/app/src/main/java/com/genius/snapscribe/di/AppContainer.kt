package com.genius.snapscribe.di

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.genius.snapscribe.data.local.DataStoreSettingsRepository
import com.genius.snapscribe.data.local.SettingsRepository
import com.genius.snapscribe.data.local.db.SnapScribeDatabase
import com.genius.snapscribe.data.ocr.OcrProcessor
import com.genius.snapscribe.data.ocr.SmartClassifier
import com.genius.snapscribe.data.repository.DataStoreSessionRepository
import com.genius.snapscribe.data.repository.RoomSnapRepository
import com.genius.snapscribe.data.repository.SessionRepository
import com.genius.snapscribe.data.repository.SnapRepository
import com.genius.snapscribe.data.worker.GalleryIndexScheduler
import com.genius.snapscribe.data.worker.GalleryScanner

class AppContainer(
    context: Context,
    snapRepository: SnapRepository? = null,
    settingsRepository: SettingsRepository? = null,
    sessionRepository: SessionRepository? = null,
    ocrProcessor: OcrProcessor? = null,
    val smartClassifier: SmartClassifier = SmartClassifier(),
    galleryScanner: GalleryScanner? = null,
    galleryIndexScheduler: GalleryIndexScheduler? = null,
) {
    private val appContext = context.applicationContext

    val database: SnapScribeDatabase by lazy {
        SnapScribeDatabase.create(appContext)
    }

    val ocrProcessor: OcrProcessor = ocrProcessor ?: OcrProcessor(appContext)

    val snapRepository: SnapRepository = snapRepository ?: RoomSnapRepository(database.snapDao())

    val settingsRepository: SettingsRepository =
        settingsRepository ?: DataStoreSettingsRepository(appContext)

    val sessionRepository: SessionRepository = sessionRepository ?: DataStoreSessionRepository(appContext)

    val galleryScanner: GalleryScanner? = galleryScanner ?: (this.snapRepository as? RoomSnapRepository)?.let { roomRepo ->
        GalleryScanner(
            context = appContext,
            repository = roomRepo,
            ocrProcessor = this.ocrProcessor,
            smartClassifier = this.smartClassifier,
        )
    }

    val galleryIndexScheduler: GalleryIndexScheduler? = galleryIndexScheduler ?: if (this.galleryScanner != null) {
        GalleryIndexScheduler(appContext)
    } else {
        null
    }
}

inline fun <reified VM : ViewModel> viewModelFactory(
    crossinline creator: () -> VM,
): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T = creator() as T
}
