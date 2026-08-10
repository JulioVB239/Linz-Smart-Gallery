package com.linz.smartgallery.domain.presentation

import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.linz.smartgallery.domain.gallery.GroupingMode
import com.linz.smartgallery.domain.gallery.SortingMode
import com.linz.smartgallery.domain.model.MediaItem
import com.linz.smartgallery.domain.model.MediaType
import java.time.Instant
import java.time.ZoneOffset
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class GalleryPresentationTest {
    private val now = Instant.parse("2026-08-09T12:00:00Z").toEpochMilli()

    @Test fun mimeFiltersKeepGifSeparateFromStaticImages() {
        val items = listOf(item(1, "a.jpg", "image/jpeg"), item(2, "b.gif", "image/gif"), item(3, "c.mp4", "video/mp4", MediaType.VIDEO))
        assertEquals(listOf(1L), GalleryPresentation.filter(items, GalleryQuery(mediaFilter = MediaFilter.IMAGES), now).map { it.id })
        assertEquals(listOf(2L), GalleryPresentation.filter(items, GalleryQuery(mediaFilter = MediaFilter.GIFS), now).map { it.id })
        assertEquals(listOf(3L), GalleryPresentation.filter(items, GalleryQuery(mediaFilter = MediaFilter.VIDEOS), now).map { it.id })
    }

    @Test fun periodSearchAndAlbumScopeCombine() {
        val recent = item(1, "IMG_2026.jpg", "image/jpeg", date = now - 86_400_000, bucket = "camera")
        val old = item(2, "IMG_2025.jpg", "image/jpeg", date = now - 40 * 86_400_000L, bucket = "camera")
        val other = item(3, "IMG_2026.jpg", "image/jpeg", date = now, bucket = "other")
        val query = GalleryQuery(GalleryScope.Album("camera", "Camera"), MediaFilter.ALL, PeriodFilter.LAST_7_DAYS, "IMG_2026")
        assertEquals(listOf(1L), GalleryPresentation.filter(listOf(recent, old, other), query, now, ZoneOffset.UTC).map { it.id })
    }

    @Test fun albumsAggregateWithoutQueriesPerAlbum() {
        val albums = GalleryPresentation.albums(listOf(item(1, "a", size = 2_000, bucket = "a"), item(2, "b", size = 3_000, bucket = "a"), item(3, "c", size = 7_000, bucket = "b")))
        val a = albums.first { it.key == "a" }
        assertEquals(2, a.itemCount)
        assertEquals(5_000, a.totalSizeBytes)
    }

    @Test fun selectionDetailsAggregateAndOnlyExposeCommonValues() {
        val details = GalleryPresentation.selectionDetails(listOf(item(1, "a.gif", "image/gif", size = 3_000, bucket = "a"), item(2, "b.mp4", "video/mp4", MediaType.VIDEO, 5_000, bucket = "b")))
        assertEquals(2, details.totalCount)
        assertEquals(8_000, details.totalSizeBytes)
        assertEquals(0, details.imageCount)
        assertEquals(1, details.videoCount)
        assertEquals(1, details.gifCount)
        assertEquals(2, details.folderCount)
        assertNull(details.commonFolder)
        assertNull(details.commonMimeType)
    }

    @Test fun fastScrollBubbleFollowsSortingMeaning() {
        val media = item(1, "sample.jpg", size = 3_720_000_000)
        assertEquals("3,72 GB", GalleryPresentation.fastScrollLabel(media, GroupingMode.NONE, SortingMode.LARGEST, Locale.forLanguageTag("pt-BR"), ZoneOffset.UTC))
        assertEquals("S", GalleryPresentation.fastScrollLabel(media, GroupingMode.NONE, SortingMode.NAME_ASC, Locale.US, ZoneOffset.UTC))
    }

    @Test fun albumSortingIsIndependentAndUsesNewestMediaForRecency() {
        val items = listOf(
            item(1, "a1.jpg", size = 1_000, date = now - 2_000, bucket = "alpha"),
            item(2, "a2.jpg", size = 2_000, date = now, bucket = "alpha"),
            item(3, "b.jpg", size = 9_000, date = now - 1_000, bucket = "beta"),
        )
        assertEquals(listOf("alpha", "beta"), GalleryPresentation.albums(items, AlbumSortMode.NAME_ASC).map { it.key })
        assertEquals(listOf("beta", "alpha"), GalleryPresentation.albums(items, AlbumSortMode.NAME_DESC).map { it.key })
        assertEquals(listOf("beta", "alpha"), GalleryPresentation.albums(items, AlbumSortMode.SIZE_DESC).map { it.key })
        assertEquals(listOf("alpha", "beta"), GalleryPresentation.albums(items, AlbumSortMode.SIZE_ASC).map { it.key })
        assertEquals(listOf("alpha", "beta"), GalleryPresentation.albums(items, AlbumSortMode.ITEM_COUNT_DESC).map { it.key })
        assertEquals(listOf("beta", "alpha"), GalleryPresentation.albums(items, AlbumSortMode.ITEM_COUNT_ASC).map { it.key })
        assertEquals(listOf("alpha", "beta"), GalleryPresentation.albums(items, AlbumSortMode.RECENT_DESC).map { it.key })
        assertEquals(listOf("beta", "alpha"), GalleryPresentation.albums(items, AlbumSortMode.RECENT_ASC).map { it.key })
    }

    private fun item(
        id: Long,
        name: String,
        mime: String? = "image/jpeg",
        type: MediaType = MediaType.IMAGE,
        size: Long? = 1_000,
        date: Long = now,
        bucket: String = "camera",
    ) = MediaItem(id, Uri.parse("content://media/$id"), name, mime, type, size, date, date, date, 100, 100, null, "Pictures/$bucket/", bucket, bucket.replaceFirstChar(Char::uppercase))
}
