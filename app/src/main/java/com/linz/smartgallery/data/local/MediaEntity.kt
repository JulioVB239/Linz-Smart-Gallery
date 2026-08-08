package com.linz.smartgallery.data.local

import androidx.room.Entity
import androidx.room.Index
import com.linz.smartgallery.domain.model.MediaItem
import com.linz.smartgallery.domain.model.MediaType
import com.linz.smartgallery.domain.util.effectiveMediaDateMillis
import android.net.Uri

@Entity(
    tableName = "media",
    primaryKeys = ["mediaType", "id"],
    indices = [
        Index(value = ["effectiveDateMillis"]),
        Index(value = ["mediaType"]),
        Index(value = ["sizeBytes"]),
        Index(value = ["bucketId"]),
        Index(value = ["generationModified"]),
    ],
)
data class MediaEntity(
    val mediaType: String,
    val id: Long,
    val contentUri: String,
    val displayName: String?,
    val mimeType: String?,
    val sizeBytes: Long?,
    val dateTakenMillis: Long?,
    val dateAddedMillis: Long?,
    val dateModifiedMillis: Long?,
    val effectiveDateMillis: Long,
    val width: Int?,
    val height: Int?,
    val durationMs: Long?,
    val relativePath: String?,
    val bucketId: String?,
    val bucketName: String?,
    val generationAdded: Long?,
    val generationModified: Long?,
)

fun MediaItem.toEntity(): MediaEntity = MediaEntity(
    mediaType = mediaType.name,
    id = id,
    contentUri = uri.toString(),
    displayName = displayName,
    mimeType = mimeType,
    sizeBytes = sizeBytes,
    dateTakenMillis = dateTakenMillis,
    dateAddedMillis = dateAddedMillis,
    dateModifiedMillis = dateModifiedMillis,
    effectiveDateMillis = effectiveMediaDateMillis(
        dateTakenMillis = dateTakenMillis,
        dateAddedMillis = dateAddedMillis,
        dateModifiedMillis = dateModifiedMillis,
    ),
    width = width,
    height = height,
    durationMs = durationMs,
    relativePath = relativePath,
    bucketId = bucketId,
    bucketName = bucketName,
    generationAdded = generationAdded,
    generationModified = generationModified,
)

fun MediaEntity.toDomain(): MediaItem = MediaItem(
    id = id,
    uri = Uri.parse(contentUri),
    displayName = displayName,
    mimeType = mimeType,
    mediaType = MediaType.valueOf(mediaType),
    sizeBytes = sizeBytes,
    dateAddedMillis = dateAddedMillis,
    dateModifiedMillis = dateModifiedMillis,
    dateTakenMillis = dateTakenMillis,
    width = width,
    height = height,
    durationMs = durationMs,
    relativePath = relativePath,
    bucketId = bucketId,
    bucketName = bucketName,
    generationAdded = generationAdded,
    generationModified = generationModified,
)
