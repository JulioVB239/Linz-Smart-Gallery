package com.linz.smartgallery

import org.junit.Assert.assertEquals
import org.junit.Test

class ThumbnailBackendTest {
    @Test
    fun `MediaStore is the production default`() {
        assertEquals(ThumbnailBackend.MEDIASTORE, ThumbnailBackend.fromBenchmarkExtra(null))
        assertEquals(ThumbnailBackend.MEDIASTORE, ThumbnailBackend.fromBenchmarkExtra("mediastore"))
    }

    @Test
    fun `Coil remains selectable for controlled benchmarks`() {
        assertEquals(ThumbnailBackend.COIL, ThumbnailBackend.fromBenchmarkExtra("coil"))
    }
}
