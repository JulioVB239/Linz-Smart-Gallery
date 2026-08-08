package com.linz.smartgallery.domain.util

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class ByteFormatterTest {
    @Test
    fun formatsBytesAndBinaryUnits() {
        assertEquals("0 B", formatBytes(0, Locale.US))
        assertEquals("999 B", formatBytes(999, Locale.US))
        assertEquals("1 KB", formatBytes(1_024, Locale.US))
        assertEquals("1.5 MB", formatBytes(1_572_864, Locale.US))
        assertEquals("2 GB", formatBytes(2_147_483_648, Locale.US))
        assertEquals("1 TB", formatBytes(1_099_511_627_776, Locale.US))
    }
}
