package com.linz.smartgallery.data.sync

import org.junit.Assert.assertEquals
import org.junit.Test

class SyncPlannerTest {
    private val saved = MediaSyncState("version-a", 10L, 1L, "complete", "full")

    @Test fun `empty or untrusted index uses full sync`() {
        assertEquals(SyncPlan.FULL, chooseSyncPlan(0, saved, "version-a", 10, "full"))
        assertEquals(SyncPlan.FULL, chooseSyncPlan(1, null, "version-a", 10, "full"))
        assertEquals(SyncPlan.FULL, chooseSyncPlan(1, saved, "version-b", 10, "full"))
        assertEquals(SyncPlan.FULL, chooseSyncPlan(1, saved, "version-a", 10, "partial"))
    }

    @Test fun `new generation uses incremental sync`() {
        assertEquals(SyncPlan.INCREMENTAL, chooseSyncPlan(1, saved, "version-a", 11, "full"))
    }

    @Test fun `same generation avoids media query`() {
        assertEquals(SyncPlan.NONE, chooseSyncPlan(1, saved, "version-a", 10, "full"))
    }

    @Test fun `generation unavailable uses safe full sync`() {
        assertEquals(SyncPlan.FULL, chooseSyncPlan(1, saved, "version-a", null, "full"))
        assertEquals(SyncPlan.FULL, chooseSyncPlan(1, saved, "version-a", 9, "full"))
    }
}
