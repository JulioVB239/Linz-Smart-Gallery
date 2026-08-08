package com.linz.smartgallery.domain.util

import org.junit.Assert.assertEquals
import org.junit.Test

class MediaPresentationTest {
    @Test
    fun `effective date prefers taken then added then modified`() {
        assertEquals(300L, effectiveMediaDateMillis(300L, 200L, 100L))
        assertEquals(200L, effectiveMediaDateMillis(null, 200L, 100L))
        assertEquals(100L, effectiveMediaDateMillis(0L, null, 100L))
        assertEquals(Long.MIN_VALUE, effectiveMediaDateMillis(null, null, null))
    }

    @Test
    fun `duration formats minutes and hours`() {
        assertEquals("0:32", formatDuration(32_999L))
        assertEquals("3:15", formatDuration(195_000L))
        assertEquals("1:04:22", formatDuration(3_862_000L))
    }
}
