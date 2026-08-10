package com.linz.smartgallery.data.local

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert

data class MediaKeyRow(val mediaType: String, val id: Long, val contentUri: String)

data class MediaGridRow(
    val id: Long,
    val contentUri: String,
    val displayName: String?,
    val mimeType: String?,
    val mediaType: String,
    val durationMs: Long?,
    val effectiveDateMillis: Long?,
    val dateModifiedMillis: Long?,
    val sizeBytes: Long?,
    val width: Int?,
    val height: Int?,
    val relativePath: String?,
    val bucketId: String?,
    val bucketName: String?,
)

data class MediaAggregateRow(
    val imageCount: Long,
    val videoCount: Long,
    val imageSizeBytes: Long,
    val videoSizeBytes: Long,
    val unknownSizeCount: Long,
    val totalVideoDurationMs: Long,
)

@Dao
interface MediaDao {
    @Upsert
    suspend fun upsertAll(items: List<MediaEntity>)

    @Query("SELECT * FROM media ORDER BY effectiveDateMillis DESC, id DESC")
    suspend fun getAllOrdered(): List<MediaEntity>

    @Query(
        "SELECT id, contentUri, displayName, mimeType, mediaType, durationMs, effectiveDateMillis, dateModifiedMillis, " +
            "sizeBytes, width, height, relativePath, bucketId, bucketName " +
            "FROM media ORDER BY effectiveDateMillis DESC, id DESC",
    )
    suspend fun getGridOrdered(): List<MediaGridRow>

    @Query("SELECT COUNT(*) FROM media")
    suspend fun count(): Long

    @Query("SELECT mediaType, id, contentUri FROM media")
    suspend fun getAllKeys(): List<MediaKeyRow>

    @Query("SELECT * FROM media WHERE contentUri IN (:contentUris)")
    suspend fun getByContentUris(contentUris: List<String>): List<MediaEntity>

    @Query("DELETE FROM media WHERE contentUri IN (:contentUris)")
    suspend fun deleteByContentUris(contentUris: List<String>)

    @Query("DELETE FROM media")
    suspend fun clearAll()

    @Query(
        """
        SELECT
            COALESCE(SUM(CASE WHEN mediaType = 'IMAGE' THEN 1 ELSE 0 END), 0) AS imageCount,
            COALESCE(SUM(CASE WHEN mediaType = 'VIDEO' THEN 1 ELSE 0 END), 0) AS videoCount,
            COALESCE(SUM(CASE WHEN mediaType = 'IMAGE' THEN sizeBytes ELSE 0 END), 0) AS imageSizeBytes,
            COALESCE(SUM(CASE WHEN mediaType = 'VIDEO' THEN sizeBytes ELSE 0 END), 0) AS videoSizeBytes,
            COALESCE(SUM(CASE WHEN sizeBytes IS NULL THEN 1 ELSE 0 END), 0) AS unknownSizeCount,
            COALESCE(SUM(CASE WHEN mediaType = 'VIDEO' THEN durationMs ELSE 0 END), 0) AS totalVideoDurationMs
        FROM media
        """,
    )
    suspend fun aggregate(): MediaAggregateRow
}
