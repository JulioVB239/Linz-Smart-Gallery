package com.linz.smartgallery.domain.model

import androidx.compose.runtime.Immutable

@Immutable
data class MediaLibraryStats(
    val imageCount: Long,
    val videoCount: Long,
    val imageSizeBytes: Long,
    val videoSizeBytes: Long,
    val unknownSizeCount: Long,
    val totalVideoDurationMs: Long,
) {
    val totalCount: Long
        get() = imageCount + videoCount

    val totalSizeBytes: Long
        get() = saturatedAdd(imageSizeBytes, videoSizeBytes)

    companion object {
        fun from(items: Iterable<MediaItem>): MediaLibraryStats =
            MediaLibraryStatsAccumulator().apply {
                items.forEach { item ->
                    add(
                        mediaType = item.mediaType,
                        sizeBytes = item.sizeBytes,
                        durationMs = item.durationMs,
                    )
                }
            }.toStats()
    }
}

internal class MediaLibraryStatsAccumulator {
    private var imageCount = 0L
    private var videoCount = 0L
    private var imageSizeBytes = 0L
    private var videoSizeBytes = 0L
    private var unknownSizeCount = 0L
    private var totalVideoDurationMs = 0L

    fun add(mediaType: MediaType, sizeBytes: Long?, durationMs: Long?) {
        when (mediaType) {
            MediaType.IMAGE -> {
                imageCount++
                if (sizeBytes == null) {
                    unknownSizeCount++
                } else {
                    imageSizeBytes = saturatedAdd(imageSizeBytes, sizeBytes)
                }
            }

            MediaType.VIDEO -> {
                videoCount++
                if (sizeBytes == null) {
                    unknownSizeCount++
                } else {
                    videoSizeBytes = saturatedAdd(videoSizeBytes, sizeBytes)
                }
                if (durationMs != null) {
                    totalVideoDurationMs = saturatedAdd(totalVideoDurationMs, durationMs)
                }
            }
        }
    }

    fun toStats(): MediaLibraryStats = MediaLibraryStats(
        imageCount = imageCount,
        videoCount = videoCount,
        imageSizeBytes = imageSizeBytes,
        videoSizeBytes = videoSizeBytes,
        unknownSizeCount = unknownSizeCount,
        totalVideoDurationMs = totalVideoDurationMs,
    )
}

private fun saturatedAdd(left: Long, right: Long): Long =
    if (right > 0 && left > Long.MAX_VALUE - right) Long.MAX_VALUE else left + right
