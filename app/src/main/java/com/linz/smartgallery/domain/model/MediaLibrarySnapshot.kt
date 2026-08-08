package com.linz.smartgallery.domain.model

import androidx.compose.runtime.Immutable

@Immutable
data class MediaLibrarySnapshot(
    val items: List<MediaItem>,
    val stats: MediaLibraryStats,
    val scanDurationMillis: Long,
)
