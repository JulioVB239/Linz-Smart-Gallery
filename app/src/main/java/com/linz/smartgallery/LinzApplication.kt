package com.linz.smartgallery

import android.app.Application
import androidx.room.Room
import com.linz.smartgallery.data.local.MediaDatabase
import com.linz.smartgallery.media.thumbnail.CoilThumbnailLoader
import com.linz.smartgallery.media.thumbnail.MediaStoreThumbnailLoader
import com.linz.smartgallery.media.thumbnail.ThumbnailLoader

enum class ThumbnailBackend {
    COIL,
    MEDIASTORE;

    companion object {
        fun fromBenchmarkExtra(value: String?): ThumbnailBackend =
            if (value.equals("coil", ignoreCase = true)) COIL else MEDIASTORE
    }
}

class LinzApplication : Application() {
    val mediaDatabase: MediaDatabase by lazy {
        Room.databaseBuilder(
            applicationContext,
            MediaDatabase::class.java,
            "linz-media-index.db",
        ).build()
    }
    private val coilThumbnailLoader by lazy { CoilThumbnailLoader(this) }
    private val mediaStoreThumbnailLoader by lazy { MediaStoreThumbnailLoader(this) }

    fun thumbnailLoader(backend: ThumbnailBackend): ThumbnailLoader = when (backend) {
        ThumbnailBackend.COIL -> coilThumbnailLoader
        ThumbnailBackend.MEDIASTORE -> mediaStoreThumbnailLoader
    }
}
