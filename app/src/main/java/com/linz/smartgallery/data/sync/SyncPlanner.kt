package com.linz.smartgallery.data.sync

enum class SyncPlan { FULL, INCREMENTAL, NONE }

fun chooseSyncPlan(
    localItemCount: Long,
    savedState: MediaSyncState?,
    currentVersion: String,
    currentGeneration: Long?,
    currentAccessScope: String,
): SyncPlan = when {
    localItemCount == 0L -> SyncPlan.FULL
    savedState == null -> SyncPlan.FULL
    savedState.status != "complete" -> SyncPlan.FULL
    savedState.mediaStoreVersion != currentVersion -> SyncPlan.FULL
    savedState.accessScope != currentAccessScope -> SyncPlan.FULL
    currentGeneration == null || savedState.generation == null -> SyncPlan.FULL
    currentGeneration < savedState.generation -> SyncPlan.FULL
    currentGeneration > savedState.generation -> SyncPlan.INCREMENTAL
    else -> SyncPlan.NONE
}
