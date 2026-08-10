package com.linz.smartgallery.domain.util

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class ByteFormatterTest {
    @Test
    fun formatsBytesWithDecimalUnits() {
        assertEquals("0 B", formatBytes(0, Locale.US))
        assertEquals("850 B", formatBytes(850, Locale.US))
        assertEquals("1 KB", formatBytes(1_000, Locale.US))
        assertEquals("42.7 KB", formatBytes(42_700, Locale.US))
        assertEquals("18.3 MB", formatBytes(18_300_000, Locale.US))
        assertEquals("3.72 GB", formatBytes(3_720_000_000, Locale.US))
        assertEquals("1 TB", formatBytes(1_000_000_000_000, Locale.US))
    }

    @Test
    fun respectsBrazilianDecimalSeparator() {
        assertEquals("3,72 GB", formatBytes(3_720_000_000, Locale.forLanguageTag("pt-BR")))
    }
}
