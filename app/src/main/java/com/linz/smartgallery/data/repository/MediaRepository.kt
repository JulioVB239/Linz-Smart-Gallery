package com.linz.smartgallery.data.repository

import android.util.Log
import com.linz.smartgallery.data.local.LocalMediaDataSource
import com.linz.smartgallery.data.mediastore.MediaStoreDataSource
import com.linz.smartgallery.data.sync.MediaSyncStateStore
import com.linz.smartgallery.data.sync.SyncPlan
import com.linz.smartgallery.data.sync.chooseSyncPlan
import com.linz.smartgallery.domain.model.MediaItem
import com.linz.smartgallery.domain.model.MediaLibrarySnapshot
import com.linz.smartgallery.domain.model.MediaLibraryStats
import com.linz.smartgallery.domain.util.effectiveMediaDateMillis
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class MediaSyncResult(
    val snapshot: MediaLibrarySnapshot?,
    val plan: SyncPlan,
    val changedCount: Int,
    val removedCount: Int,
    val elapsedMillis: Long,
)

class MediaRepository(
    private val dataSource: MediaStoreDataSource,
    private val localDataSource: LocalMediaDataSource,
    private val syncStateStore: MediaSyncStateStore,
    processScope: CoroutineScope,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    private val syncMutex = Mutex()
    @Volatile private var memoryItems: List<MediaItem>? = null
    val mediaStoreChanges: Flow<Unit> = dataSource.observeChanges().shareIn(
        scope = processScope,
        started = SharingStarted.Eagerly,
        replay = 0,
    )

    suspend fun loadCachedLibrary(accessScope: String): MediaLibrarySnapshot? = withContext(ioDispatcher) {
        val state = syncStateStore.read()
        if (state?.accessScope != accessScope || localDataSource.count() == 0L) return@withContext null
        if (state.mediaStoreVersion != dataSource.currentVersion()) return@withContext null
        val currentGeneration = dataSource.currentGeneration()
        if (currentGeneration != null && state.generation != null && currentGeneration < state.generation) {
            return@withContext null
        }
        val startedAt = System.nanoTime()
        val items = localDataSource.getGridOrdered()
        val stats = localDataSource.getStats()
        memoryItems = items
        val elapsedMillis = elapsedSince(startedAt)
        Log.i(TAG, "Room cache loaded: ${items.size} items, read=$elapsedMillis ms")
        MediaLibrarySnapshot(items, stats, elapsedMillis)
    }

    suspend fun synchronize(
        readImages: Boolean,
        readVideos: Boolean,
        accessScope: String,
        forceFull: Boolean = false,
    ): MediaSyncResult = withContext(ioDispatcher) {
        syncMutex.withLock {
            val startedAt = System.nanoTime()
            val version = dataSource.currentVersion()
            val generation = dataSource.currentGeneration()
            val localCount = localDataSource.count()
            val plan = if (forceFull) {
                SyncPlan.FULL
            } else {
                chooseSyncPlan(localCount, syncStateStore.read(), version, generation, accessScope)
            }
            val result = when (plan) {
                SyncPlan.FULL -> fullSync(readImages, readVideos, startedAt)
                SyncPlan.INCREMENTAL -> incrementalSync(
                    readImages,
                    readVideos,
                    syncStateStore.read()?.generation ?: 0L,
                    startedAt,
                )
                SyncPlan.NONE -> MediaSyncResult(null, plan, 0, 0, elapsedSince(startedAt))
            }
            syncStateStore.writeComplete(version, generation, accessScope)
            Log.i(
                TAG,
                "Media sync completed: plan=${result.plan}, changed=${result.changedCount}, " +
                    "removed=${result.removedCount}, total=${result.elapsedMillis} ms, " +
                    "generation=${generation ?: "unavailable"}",
            )
            result
        }
    }

    private suspend fun fullSync(
        readImages: Boolean,
        readVideos: Boolean,
        startedAt: Long,
    ): MediaSyncResult {
        val queryStartedAt = System.nanoTime()
        val items = queryAndSort(readImages, readVideos)
        val queryMillis = elapsedSince(queryStartedAt)
        val stats = MediaLibraryStats.from(items)
        val write = localDataSource.replaceAll(items)
        val elapsedMillis = elapsedSince(startedAt)
        Log.i(
            TAG,
            "Full media index: ${stats.totalCount} items, query=$queryMillis ms, " +
                "mapping=${write.mappingMillis} ms, write=${write.writeMillis} ms, total=$elapsedMillis ms",
        )
        memoryItems = items
        return MediaSyncResult(
            snapshot = MediaLibrarySnapshot(items, stats, elapsedMillis),
            plan = SyncPlan.FULL,
            changedCount = items.size,
            removedCount = 0,
            elapsedMillis = elapsedMillis,
        )
    }

    private suspend fun incrementalSync(
        readImages: Boolean,
        readVideos: Boolean,
        previousGeneration: Long,
        startedAt: Long,
    ): MediaSyncResult {
        val changed = queryAndSort(readImages, readVideos, previousGeneration)
        val currentUris = dataSource.queryKeys(readImages, readVideos).mapTo(mutableSetOf()) { it.contentUri }
        val write = localDataSource.applyIncremental(changed, currentUris)
        val changedUris = changed.mapTo(mutableSetOf()) { it.uri.toString() }
        val previous = memoryItems ?: localDataSource.getGridOrdered()
        val retained = previous.asSequence()
            .filterNot { it.uri.toString() in changedUris || it.uri.toString() in write.removedContentUris }
            .toList()
        val merged = if (changed.isEmpty()) {
            retained
        } else {
            (retained + changed).sortedWith(defaultOrder)
        }
        memoryItems = merged
        val snapshot = MediaLibrarySnapshot(
            items = merged,
            stats = localDataSource.getStats(),
            scanDurationMillis = elapsedSince(startedAt),
        )
        return MediaSyncResult(
            snapshot = snapshot,
            plan = SyncPlan.INCREMENTAL,
            changedCount = write.changedCount,
            removedCount = write.removedCount,
            elapsedMillis = elapsedSince(startedAt),
        )
    }

    private fun queryAndSort(
        readImages: Boolean,
        readVideos: Boolean,
        minGenerationExclusive: Long? = null,
    ): List<MediaItem> = mutableListOf<MediaItem>().apply {
        if (readImages) addAll(dataSource.queryImages(minGenerationExclusive))
        if (readVideos) addAll(dataSource.queryVideos(minGenerationExclusive))
        sortWith(defaultOrder)
    }

    private companion object {
        const val TAG = "MediaRepository"
        val defaultOrder = compareByDescending<MediaItem> {
            effectiveMediaDateMillis(
                dateTakenMillis = it.dateTakenMillis,
                dateAddedMillis = it.dateAddedMillis,
                dateModifiedMillis = it.dateModifiedMillis,
            )
        }.thenByDescending { it.id }
        fun elapsedSince(startedAtNanos: Long): Long =
            (System.nanoTime() - startedAtNanos) / 1_000_000L
    }
}
