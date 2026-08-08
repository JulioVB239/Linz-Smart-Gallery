package com.linz.smartgallery.data.sync

import android.content.Context

data class MediaSyncState(
    val mediaStoreVersion: String,
    val generation: Long?,
    val completedAtMillis: Long,
    val status: String,
    val accessScope: String,
)

class MediaSyncStateStore(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences(
        "media-sync-state",
        Context.MODE_PRIVATE,
    )

    fun read(): MediaSyncState? {
        val version = preferences.getString(KEY_VERSION, null) ?: return null
        return MediaSyncState(
            mediaStoreVersion = version,
            generation = preferences.getLong(KEY_GENERATION, NO_GENERATION).takeIf { it != NO_GENERATION },
            completedAtMillis = preferences.getLong(KEY_COMPLETED_AT, 0L),
            status = preferences.getString(KEY_STATUS, STATUS_COMPLETE) ?: STATUS_COMPLETE,
            accessScope = preferences.getString(KEY_ACCESS_SCOPE, "") ?: "",
        )
    }

    fun writeComplete(version: String, generation: Long?, accessScope: String) {
        check(
            preferences.edit()
                .putString(KEY_VERSION, version)
                .putLong(KEY_GENERATION, generation ?: NO_GENERATION)
                .putLong(KEY_COMPLETED_AT, System.currentTimeMillis())
                .putString(KEY_STATUS, STATUS_COMPLETE)
                .putString(KEY_ACCESS_SCOPE, accessScope)
                .commit(),
        ) { "Unable to persist MediaStore sync state" }
    }

    private companion object {
        const val KEY_VERSION = "media_store_version"
        const val KEY_GENERATION = "generation"
        const val KEY_COMPLETED_AT = "completed_at"
        const val KEY_STATUS = "status"
        const val KEY_ACCESS_SCOPE = "access_scope"
        const val STATUS_COMPLETE = "complete"
        const val NO_GENERATION = -1L
    }
}
