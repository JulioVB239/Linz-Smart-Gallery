package com.linz.smartgallery.domain.model

import android.net.Uri
import androidx.compose.runtime.Immutable

@Immutable
data class MediaItem(
    val id: Long,
    val uri: Uri,
    val displayName: String?,
    val mimeType: String?,
    val mediaType: MediaType,
    val sizeBytes: Long?,
    // All dates are normalized to Unix epoch milliseconds at the data-source boundary.
    val dateAddedMillis: Long?,
    val dateModifiedMillis: Long?,
    val dateTakenMillis: Long?,
    val width: Int?,
    val height: Int?,
    val durationMs: Long?,
    val relativePath: String?,
    val bucketId: String?,
    val bucketName: String?,
    val generationAdded: Long? = null,
    val generationModified: Long? = null,
)
