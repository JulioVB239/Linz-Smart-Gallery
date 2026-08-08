package com.linz.smartgallery.data.local

import androidx.room.withTransaction
import com.linz.smartgallery.domain.model.MediaItem
import com.linz.smartgallery.domain.model.MediaLibraryStats

data class LocalIndexWriteMetrics(
    val mappingMillis: Long,
    val writeMillis: Long,
)

class LocalMediaDataSource(private val database: MediaDatabase) {
    private val dao = database.mediaDao()

    suspend fun count(): Long = dao.count()

    suspend fun getAllOrdered(): List<MediaItem> = dao.getAllOrdered().map(MediaEntity::toDomain)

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
}
