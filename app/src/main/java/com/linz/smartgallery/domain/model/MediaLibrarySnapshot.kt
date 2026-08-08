package com.linz.smartgallery.domain.model

data class MediaLibrarySnapshot(
    val items: List<MediaItem>,
    val stats: MediaLibraryStats,
    val scanDurationMillis: Long,
)
