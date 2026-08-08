package com.linz.smartgallery.domain.model

import org.junit.Assert.assertEquals
import org.junit.Test

class MediaLibraryStatsAccumulatorTest {
    @Test
    fun aggregatesCountsSizesDurationAndUnknownSizes() {
        val stats = MediaLibraryStatsAccumulator().apply {
            add(MediaType.IMAGE, sizeBytes = 100, durationMs = null)
            add(MediaType.IMAGE, sizeBytes = null, durationMs = null)
            add(MediaType.VIDEO, sizeBytes = 900, durationMs = 3_000)
        }.toStats()

        assertEquals(2, stats.imageCount)
        assertEquals(1, stats.videoCount)
        assertEquals(3, stats.totalCount)
        assertEquals(100, stats.imageSizeBytes)
        assertEquals(900, stats.videoSizeBytes)
        assertEquals(1_000, stats.totalSizeBytes)
        assertEquals(1, stats.unknownSizeCount)
        assertEquals(3_000, stats.totalVideoDurationMs)
    }
}
