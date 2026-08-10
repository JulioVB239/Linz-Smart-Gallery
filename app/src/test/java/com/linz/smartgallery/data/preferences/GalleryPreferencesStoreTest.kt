package com.linz.smartgallery.data.preferences

import com.linz.smartgallery.domain.gallery.GroupingMode
import com.linz.smartgallery.domain.gallery.SortingMode
import com.linz.smartgallery.domain.presentation.MediaFilter
import com.linz.smartgallery.domain.presentation.AlbumSortMode
import org.junit.Assert.assertEquals
import org.junit.Test

class GalleryPreferencesStoreTest {
    @Test fun `preference names round trip and invalid values use defaults`() {
        assertEquals(GroupingMode.MONTH, GalleryPreferencesStore.decodeGrouping(GroupingMode.MONTH.name))
        assertEquals(SortingMode.LARGEST, GalleryPreferencesStore.decodeSorting(SortingMode.LARGEST.name))
        assertEquals(GroupingMode.NONE, GalleryPreferencesStore.decodeGrouping("invalid"))
        assertEquals(SortingMode.NEWEST, GalleryPreferencesStore.decodeSorting(null))
        assertEquals(MediaFilter.VIDEOS, GalleryPreferencesStore.decodeMediaFilter(MediaFilter.VIDEOS.name))
        assertEquals(MediaFilter.ALL, GalleryPreferencesStore.decodeMediaFilter("invalid"))
        assertEquals(AlbumSortMode.SIZE_DESC, GalleryPreferencesStore.decodeAlbumSort(AlbumSortMode.SIZE_DESC.name))
        assertEquals(AlbumSortMode.RECENT_DESC, GalleryPreferencesStore.decodeAlbumSort("invalid"))
        assertEquals(5, GalleryPreferencesStore.decodeGridColumns(5, 2..6, 3))
        assertEquals(3, GalleryPreferencesStore.decodeGridColumns(9, 2..6, 3))
    }
}
