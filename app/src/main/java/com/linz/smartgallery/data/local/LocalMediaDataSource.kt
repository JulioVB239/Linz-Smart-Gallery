package com.linz.smartgallery.data.local

import android.net.Uri
import androidx.room.withTransaction
import com.linz.smartgallery.domain.model.MediaItem
import com.linz.smartgallery.domain.model.MediaLibraryStats
import com.linz.smartgallery.domain.model.MediaType

data class LocalIndexWriteMetrics(
    val mappingMillis: Long,
    val writeMillis: Long,
)

data class IncrementalWriteMetrics(
    val changedCount: Int,
    val removedContentUris: Set<String>,
    val writeMillis: Long,
) {
    val removedCount: Int get() = removedContentUris.size
}

class LocalMediaDataSource(private val database: MediaDatabase) {
    private val dao = database.mediaDao()

    suspend fun count(): Long = dao.count()

    suspend fun getAllOrdered(): List<MediaItem> = dao.getAllOrdered().map(MediaEntity::toDomain)

    suspend fun getGridOrdered(): List<MediaItem> = dao.getGridOrdered().map { row ->
        MediaItem(
            id = row.id,
            uri = Uri.parse(row.contentUri),
            displayName = row.displayName,
            mimeType = row.mimeType,
            mediaType = MediaType.valueOf(row.mediaType),
            sizeBytes = row.sizeBytes,
            dateAddedMillis = null,
            // Required by the operation safety snapshot so stale media is rejected
            // without forcing the gallery to load the full Room entity.
            dateModifiedMillis = row.dateModifiedMillis,
            // Preserve the normalized sort key in the lightweight grid projection.
            dateTakenMillis = row.effectiveDateMillis,
            width = row.width,
            height = row.height,
            durationMs = row.durationMs,
            relativePath = row.relativePath,
            bucketId = row.bucketId,
            bucketName = row.bucketName,
        )
    }

    suspend fun getAllContentUris(): Set<String> = dao.getAllKeys().mapTo(mutableSetOf()) { it.contentUri }

    suspend fun getStats(): MediaLibraryStats = dao.aggregate().let { aggregate ->
        MediaLibraryStats(
            imageCount = aggregate.imageCount,
            videoCount = aggregate.videoCount,
            imageSizeBytes = aggregate.imageSizeBytes,
            videoSizeBytes = aggregate.videoSizeBytes,
            unknownSizeCount = aggregate.unknownSizeCount,
            totalVideoDurationMs = aggregate.totalVideoDurationMs,
        )
    }

    suspend fun replaceAll(items: List<MediaItem>): LocalIndexWriteMetrics {
        val mappingStartedAt = System.nanoTime()
        val entities = items.map(MediaItem::toEntity)
        val mappingMillis = (System.nanoTime() - mappingStartedAt) / 1_000_000L

        val writeStartedAt = System.nanoTime()
        database.withTransaction {
            dao.clearAll()
            entities.chunked(1_000).forEach { dao.upsertAll(it) }
        }
        val writeMillis = (System.nanoTime() - writeStartedAt) / 1_000_000L
        return LocalIndexWriteMetrics(mappingMillis, writeMillis)
    }

    suspend fun deleteByContentUris(contentUris: Collection<String>) {
        contentUris.chunked(500).forEach { chunk -> dao.deleteByContentUris(chunk) }
    }

    suspend fun applyIncremental(
        changedItems: List<MediaItem>,
        currentContentUris: Set<String>,
    ): IncrementalWriteMetrics {
        val entities = changedItems.map(MediaItem::toEntity)
        val removedUris = getAllContentUris() - currentContentUris
        val startedAt = System.nanoTime()
        database.withTransaction {
            entities.chunked(1_000).forEach { dao.upsertAll(it) }
            removedUris.chunked(500).forEach { dao.deleteByContentUris(it) }
        }
        return IncrementalWriteMetrics(
            changedCount = entities.size,
            removedContentUris = removedUris,
            writeMillis = (System.nanoTime() - startedAt) / 1_000_000L,
        )
    }
}
