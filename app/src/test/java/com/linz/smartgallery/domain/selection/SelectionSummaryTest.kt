package com.linz.smartgallery.domain.selection

import org.junit.Assert.assertEquals
import org.junit.Test

class SelectionSummaryTest {
    @Test
    fun aggregatesKnownAndUnknownSizesUsingLong() {
        val summary = calculateSelectionSummary(listOf(3_000_000_000L, 4_000_000_000L, null, -1L))

        assertEquals(4, summary.count)
        assertEquals(7_000_000_000L, summary.knownSizeBytes)
        assertEquals(1, summary.unknownSizeCount)
    }

    @Test
    fun emptySelectionHasZeroTotals() {
        assertEquals(SelectionSummary(0, 0L, 0), calculateSelectionSummary(emptyList()))
    }
}
