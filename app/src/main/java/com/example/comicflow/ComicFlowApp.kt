package com.example.comicflow

import android.app.Application
import com.example.comicflow.archive.ArchiveHandler
import com.example.comicflow.archive.BundleAnalyzer
import com.example.comicflow.data.local.ComicFlowDatabase
import com.example.comicflow.data.preferences.ReaderPreferencesRepository
import com.example.comicflow.data.repository.ComicLibraryRepository
import com.example.comicflow.data.storage.StorageManager
import com.example.comicflow.imaging.ComicImageDecoder
import com.example.comicflow.imaging.ImageProcessingStudioEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class AppContainer(application: Application) {
    val database: ComicFlowDatabase = ComicFlowDatabase.getInstance(application)
    val preferencesRepository: ReaderPreferencesRepository = ReaderPreferencesRepository(application)
    val archiveHandler: ArchiveHandler = ArchiveHandler(application)
    val bundleAnalyzer: BundleAnalyzer = BundleAnalyzer(archiveHandler)
    val imageDecoder: ComicImageDecoder = ComicImageDecoder()
    val processingEngine: ImageProcessingStudioEngine = ImageProcessingStudioEngine(application)
    val storageManager: StorageManager = StorageManager(application, archiveHandler)
    val libraryRepository: ComicLibraryRepository = ComicLibraryRepository(
        dao = database.comicDao(),
        archiveHandler = archiveHandler,
        imageDecoder = imageDecoder,
        storageManager = storageManager
    )
}

class ComicFlowApp : Application() {
    lateinit var container: AppContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        appScope.launch {
            container.libraryRepository.ensureBuiltInPresetsSeeded()
        }
    }
}
