package com.linz.smartgallery.data.preferences

import android.content.Context
import com.linz.smartgallery.domain.gallery.GroupingMode
import com.linz.smartgallery.domain.gallery.SortingMode

data class GalleryPreferences(
    val groupingMode: GroupingMode = GroupingMode.NONE,
    val sortingMode: SortingMode = SortingMode.NEWEST,
)

class GalleryPreferencesStore(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences(
        "gallery-preferences",
        Context.MODE_PRIVATE,
    )

    fun read(): GalleryPreferences = GalleryPreferences(
        groupingMode = decodeGrouping(preferences.getString(KEY_GROUPING, null)),
        sortingMode = decodeSorting(preferences.getString(KEY_SORTING, null)),
    )

    fun write(groupingMode: GroupingMode, sortingMode: SortingMode) {
        check(
            preferences.edit()
                .putString(KEY_GROUPING, groupingMode.name)
                .putString(KEY_SORTING, sortingMode.name)
                .commit(),
        ) { "Unable to persist gallery preferences" }
    }

    companion object {
        fun decodeGrouping(value: String?): GroupingMode =
            runCatching { GroupingMode.valueOf(value.orEmpty()) }.getOrDefault(GroupingMode.NONE)

        fun decodeSorting(value: String?): SortingMode =
            runCatching { SortingMode.valueOf(value.orEmpty()) }.getOrDefault(SortingMode.NEWEST)

        private const val KEY_GROUPING = "grouping"
        private const val KEY_SORTING = "sorting"
    }
}
