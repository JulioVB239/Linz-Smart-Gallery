package com.linz.smartgallery

import android.app.Application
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
    private val coilThumbnailLoader by lazy { CoilThumbnailLoader(this) }
    private val mediaStoreThumbnailLoader by lazy { MediaStoreThumbnailLoader(this) }

    fun thumbnailLoader(backend: ThumbnailBackend): ThumbnailLoader = when (backend) {
        ThumbnailBackend.COIL -> coilThumbnailLoader
        ThumbnailBackend.MEDIASTORE -> mediaStoreThumbnailLoader
    }
}
