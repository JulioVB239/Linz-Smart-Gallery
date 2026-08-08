package com.linz.smartgallery.domain.gallery

import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.linz.smartgallery.domain.model.MediaItem
import com.linz.smartgallery.domain.model.MediaType
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import java.time.ZoneId
import java.util.Locale

@RunWith(AndroidJUnit4::class)
class GalleryOrganizerTest {
    private val zone = ZoneId.of("UTC")
    private val locale = Locale.forLanguageTag("pt-BR")

    @Test fun groupsByYearMonthDayAndFolder() {
        val items = listOf(item(1, 1_735_689_600_000, 10, "Camera"), item(2, 1_704_067_200_000, 20, "Screenshots"))
        assertEquals(listOf("2025", "2024"), organize(items, GroupingMode.YEAR).groups.map { it.key })
        assertEquals(listOf("2025-01", "2024-01"), organize(items, GroupingMode.MONTH).groups.map { it.key })
        assertEquals(listOf("2025-01-01", "2024-01-01"), organize(items, GroupingMode.DAY).groups.map { it.key })
        assertEquals(listOf("Camera", "Screenshots"), organize(items, GroupingMode.FOLDER).groups.map { it.key })
    }

    @Test fun sortsBySizeAndDateInsideMonth() {
        val items = listOf(item(1, 1_735_689_600_000, 10), item(2, 1_735_776_000_000, 30), item(3, 1_735_862_400_000, 20))
        assertEquals(listOf(2L, 3L, 1L), organize(items, GroupingMode.MONTH, SortingMode.LARGEST).groups.single().items.map { it.id })
        assertEquals(listOf(1L, 2L, 3L), organize(items, GroupingMode.MONTH, SortingMode.OLDEST).groups.single().items.map { it.id })
    }

    @Test fun calculatesGroupSizeWithoutInventingUnknownSize() {
        val group = organize(listOf(item(1, 1_735_689_600_000, 10), item(2, 1_735_776_000_000, null)), GroupingMode.MONTH).groups.single()
        assertEquals(10L, group.totalSizeBytes)
        assertEquals(1, group.unknownSizeCount)
    }

    private fun organize(items: List<MediaItem>, grouping: GroupingMode, sorting: SortingMode = SortingMode.NEWEST) =
        GalleryOrganizer.organize(items, grouping, sorting, zone, locale)

    private fun item(id: Long, date: Long, size: Long?, folder: String = "Camera") = MediaItem(
        id, Uri.parse("content://media/$id"), "item$id.jpg", "image/jpeg", MediaType.IMAGE,
        size, null, null, date, 100, 100, null, "Pictures/$folder/", folder, folder,
    )
}
