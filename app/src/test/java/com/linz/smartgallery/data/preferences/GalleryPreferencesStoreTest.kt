package com.linz.smartgallery.data.preferences

import com.linz.smartgallery.domain.gallery.GroupingMode
import com.linz.smartgallery.domain.gallery.SortingMode
import com.linz.smartgallery.domain.presentation.MediaFilter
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
    }
}
