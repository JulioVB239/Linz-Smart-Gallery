package com.linz.smartgallery.data.preferences

import android.content.Context
import com.linz.smartgallery.domain.gallery.GroupingMode
import com.linz.smartgallery.domain.gallery.SortingMode
import com.linz.smartgallery.domain.presentation.MediaFilter
import com.linz.smartgallery.domain.presentation.AlbumSortMode

data class GalleryPreferences(
    val groupingMode: GroupingMode = GroupingMode.NONE,
    val sortingMode: SortingMode = SortingMode.NEWEST,
    val mediaFilter: MediaFilter = MediaFilter.ALL,
    val mediaGridColumns: Int = 3,
    val albumGridColumns: Int = 2,
    val albumSortMode: AlbumSortMode = AlbumSortMode.RECENT_DESC,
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
        mediaGridColumns = decodeGridColumns(preferences.getInt(KEY_MEDIA_GRID_COLUMNS, DEFAULT_MEDIA_GRID_COLUMNS), 2..6, DEFAULT_MEDIA_GRID_COLUMNS),
        albumGridColumns = decodeGridColumns(preferences.getInt(KEY_ALBUM_GRID_COLUMNS, DEFAULT_ALBUM_GRID_COLUMNS), 2..4, DEFAULT_ALBUM_GRID_COLUMNS),
        albumSortMode = decodeAlbumSort(preferences.getString(KEY_ALBUM_SORT, null)),
    )

    fun write(
        groupingMode: GroupingMode,
        sortingMode: SortingMode,
        mediaFilter: MediaFilter,
        mediaGridColumns: Int,
        albumGridColumns: Int,
        albumSortMode: AlbumSortMode,
    ) {
        check(
            preferences.edit()
                .putString(KEY_GROUPING, groupingMode.name)
                .putString(KEY_SORTING, sortingMode.name)
                .putString(KEY_MEDIA_FILTER, mediaFilter.name)
                .putInt(KEY_MEDIA_GRID_COLUMNS, mediaGridColumns.coerceIn(2, 6))
                .putInt(KEY_ALBUM_GRID_COLUMNS, albumGridColumns.coerceIn(2, 4))
                .putString(KEY_ALBUM_SORT, albumSortMode.name)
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

        fun decodeAlbumSort(value: String?): AlbumSortMode =
            runCatching { AlbumSortMode.valueOf(value.orEmpty()) }.getOrDefault(AlbumSortMode.RECENT_DESC)

        fun decodeGridColumns(value: Int, range: IntRange, defaultValue: Int): Int =
            value.takeIf { it in range } ?: defaultValue

        private const val KEY_GROUPING = "grouping"
        private const val KEY_SORTING = "sorting"
        private const val KEY_MEDIA_FILTER = "media-filter"
        private const val KEY_MEDIA_GRID_COLUMNS = "media-grid-columns"
        private const val KEY_ALBUM_GRID_COLUMNS = "album-grid-columns"
        private const val KEY_ALBUM_SORT = "album-sort"
        const val DEFAULT_MEDIA_GRID_COLUMNS = 3
        const val DEFAULT_ALBUM_GRID_COLUMNS = 2
    }
}
