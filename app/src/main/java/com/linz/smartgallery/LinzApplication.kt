package com.linz.smartgallery

import android.app.Application
import androidx.room.Room
import com.linz.smartgallery.data.local.MediaDatabase
import com.linz.smartgallery.data.local.LocalMediaDataSource
import com.linz.smartgallery.data.mediastore.MediaStoreDataSource
import com.linz.smartgallery.data.repository.MediaRepository
import com.linz.smartgallery.data.sync.MediaSyncStateStore
import com.linz.smartgallery.media.thumbnail.CoilThumbnailLoader
import com.linz.smartgallery.media.thumbnail.MediaStoreThumbnailLoader
import com.linz.smartgallery.media.thumbnail.ThumbnailLoader
import com.linz.smartgallery.operations.MediaOperationCoordinator
import com.linz.smartgallery.operations.MediaStoreOperationDataSource
import com.linz.smartgallery.safety.OperationValidator
import com.linz.smartgallery.safety.SessionSafetyManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

enum class ThumbnailBackend {
    COIL,
    MEDIASTORE;

    companion object {
        fun fromBenchmarkExtra(value: String?): ThumbnailBackend =
            if (value.equals("coil", ignoreCase = true)) COIL else MEDIASTORE
    }
}

class LinzApplication : Application() {
    private val processScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val mediaDatabase: MediaDatabase by lazy {
        Room.databaseBuilder(
            applicationContext,
            MediaDatabase::class.java,
            "linz-media-index.db",
        ).build()
    }
    private val coilThumbnailLoader by lazy { CoilThumbnailLoader(this) }
    private val mediaStoreThumbnailLoader by lazy { MediaStoreThumbnailLoader(this) }
    val mediaRepository: MediaRepository by lazy {
        MediaRepository(
            dataSource = MediaStoreDataSource(this),
            localDataSource = LocalMediaDataSource(mediaDatabase),
            syncStateStore = MediaSyncStateStore(this),
            processScope = processScope,
        )
    }
    val sessionSafetyManager by lazy { SessionSafetyManager() }
    val mediaOperationCoordinator: MediaOperationCoordinator by lazy {
        val operationDataSource = MediaStoreOperationDataSource(this)
        MediaOperationCoordinator(
            validator = OperationValidator(operationDataSource),
            dataSource = operationDataSource,
        )
    }

    fun thumbnailLoader(backend: ThumbnailBackend): ThumbnailLoader = when (backend) {
        ThumbnailBackend.COIL -> coilThumbnailLoader
        ThumbnailBackend.MEDIASTORE -> mediaStoreThumbnailLoader
    }
}
