package com.linz.smartgallery.domain.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DateNormalizationTest {
    @Test
    fun convertsEpochSecondsToMillis() {
        assertEquals(1_700_000_000_000L, unixSecondsToMillisOrNull(1_700_000_000L))
    }

    @Test
    fun rejectsMissingInvalidAndOverflowingDates() {
        assertNull(unixSecondsToMillisOrNull(null))
        assertNull(unixSecondsToMillisOrNull(0))
        assertNull(unixSecondsToMillisOrNull(-1))
        assertNull(unixSecondsToMillisOrNull(Long.MAX_VALUE))
        assertNull(unixMillisOrNull(0))
        assertEquals(1_700_000_000_123L, unixMillisOrNull(1_700_000_000_123L))
    }
}
