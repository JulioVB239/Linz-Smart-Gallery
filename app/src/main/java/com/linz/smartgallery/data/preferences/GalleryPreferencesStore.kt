package com.linz.smartgallery.data.preferences

import android.content.Context
import com.linz.smartgallery.domain.gallery.GroupingMode
import com.linz.smartgallery.domain.gallery.SortingMode
import com.linz.smartgallery.domain.presentation.MediaFilter

data class GalleryPreferences(
    val groupingMode: GroupingMode = GroupingMode.NONE,
    val sortingMode: SortingMode = SortingMode.NEWEST,
    val mediaFilter: MediaFilter = MediaFilter.ALL,
)

class GalleryPreferencesStore(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences(
        "gallery-preferences",
        Context.MODE_PRIVATE,
    )

    fun read(): GalleryPreferences = GalleryPreferences(
        groupingMode = decodeGrouping(preferences.getString(KEY_GROUPING, null)),
        sortingMode = decodeSorting(preferences.getString(KEY_SORTING, null)),
        mediaFilter = decodeMediaFilter(preferences.getString(KEY_MEDIA_FILTER, null)),
    )

    fun write(groupingMode: GroupingMode, sortingMode: SortingMode, mediaFilter: MediaFilter) {
        check(
            preferences.edit()
                .putString(KEY_GROUPING, groupingMode.name)
                .putString(KEY_SORTING, sortingMode.name)
                .putString(KEY_MEDIA_FILTER, mediaFilter.name)
                .commit(),
        ) { "Unable to persist gallery preferences" }
    }

    companion object {
        fun decodeGrouping(value: String?): GroupingMode =
            runCatching { GroupingMode.valueOf(value.orEmpty()) }.getOrDefault(GroupingMode.NONE)

        fun decodeSorting(value: String?): SortingMode =
            runCatching { SortingMode.valueOf(value.orEmpty()) }.getOrDefault(SortingMode.NEWEST)

        fun decodeMediaFilter(value: String?): MediaFilter =
            runCatching { MediaFilter.valueOf(value.orEmpty()) }.getOrDefault(MediaFilter.ALL)

        private const val KEY_GROUPING = "grouping"
        private const val KEY_SORTING = "sorting"
        private const val KEY_MEDIA_FILTER = "media-filter"
    }
}
