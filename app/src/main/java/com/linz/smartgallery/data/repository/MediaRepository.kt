package com.linz.smartgallery.data.repository

import android.util.Log
import com.linz.smartgallery.data.mediastore.MediaStoreDataSource
import com.linz.smartgallery.domain.model.MediaLibrarySnapshot
import com.linz.smartgallery.domain.model.MediaLibraryStats
import com.linz.smartgallery.domain.model.MediaItem
import com.linz.smartgallery.domain.util.effectiveMediaDateMillis
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class MediaRepository(
    private val dataSource: MediaStoreDataSource,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    suspend fun scanLibrary(
        readImages: Boolean,
        readVideos: Boolean,
    ): MediaLibrarySnapshot = withContext(ioDispatcher) {
        val startedAtNanos = System.nanoTime()
        val items = mutableListOf<MediaItem>().apply {
            if (readImages) addAll(dataSource.queryImages())
            if (readVideos) addAll(dataSource.queryVideos())
            sortWith(
                compareByDescending<MediaItem> {
                    effectiveMediaDateMillis(
                        dateTakenMillis = it.dateTakenMillis,
                        dateAddedMillis = it.dateAddedMillis,
                        dateModifiedMillis = it.dateModifiedMillis,
                    )
                }.thenByDescending { it.id },
            )
        }
        val elapsedMillis = (System.nanoTime() - startedAtNanos) / 1_000_000L
        val stats = MediaLibraryStats.from(items)

        Log.i(
            TAG,
            "MediaStore scan completed: ${stats.totalCount} items, $elapsedMillis ms",
        )
        MediaLibrarySnapshot(
            items = items,
            stats = stats,
            scanDurationMillis = elapsedMillis,
        )
    }

    private companion object {
        const val TAG = "MediaRepository"
    }
}
