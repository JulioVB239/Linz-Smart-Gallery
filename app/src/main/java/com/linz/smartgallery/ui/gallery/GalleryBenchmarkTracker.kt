package com.linz.smartgallery.ui.gallery

import android.os.SystemClock
import android.util.Log

class GalleryBenchmarkTracker(
    private val startedAtNanos: Long = SystemClock.elapsedRealtimeNanos(),
    private val onInitialViewportReady: () -> Unit = {},
) {
    private val settledKeys = mutableSetOf<String>()
    private var initialViewportKeys: Set<String>? = null
    private var firstDataLogged = false
    private var firstThumbnailLogged = false
    private var initialViewportLogged = false

    fun onFirstData(itemCount: Int) {
        if (firstDataLogged) return
        firstDataLogged = true
        Log.i(TAG, "GalleryScreen first data: ${elapsedMillis()} ms, $itemCount items")
    }

    fun onInitialViewport(keys: Set<String>) {
        if (initialViewportLogged || keys.isEmpty() || initialViewportKeys == keys) return
        initialViewportKeys = keys
        Log.i(TAG, "Initial viewport tracked: ${keys.size} cells")
        completeViewportIfReady()
    }

    fun onInitialViewportTimeout() {
        if (initialViewportLogged) return
        val expected = initialViewportKeys ?: return
        val pending = expected.count { it !in settledKeys }
        Log.w(TAG, "Initial viewport not settled after 5 s: pending=$pending/${expected.size}")
    }

    fun onThumbnailLoaded(key: String) {
        settledKeys += key
        if (!firstThumbnailLogged) {
            firstThumbnailLogged = true
            Log.i(TAG, "First thumbnail: ${elapsedMillis()} ms")
        }
        completeViewportIfReady()
    }

    fun onThumbnailFailed(key: String) {
        settledKeys += key
        completeViewportIfReady()
    }

    private fun completeViewportIfReady() {
        val expected = initialViewportKeys ?: return
        if (initialViewportLogged || !settledKeys.containsAll(expected)) return
        initialViewportLogged = true
        Log.i(
            TAG,
            "Initial viewport settled: ${elapsedMillis()} ms, ${expected.size} cells",
        )
        onInitialViewportReady()
    }

    private fun elapsedMillis(): Long =
        (SystemClock.elapsedRealtimeNanos() - startedAtNanos) / 1_000_000L

    private companion object {
        const val TAG = "GalleryBenchmark"
    }
}
