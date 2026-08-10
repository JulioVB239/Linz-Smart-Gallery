package com.linz.smartgallery.domain.presentation

import androidx.compose.runtime.Immutable
import com.linz.smartgallery.domain.gallery.GroupingMode
import com.linz.smartgallery.domain.gallery.SortingMode
import com.linz.smartgallery.domain.model.MediaItem
import com.linz.smartgallery.domain.model.MediaType
import com.linz.smartgallery.domain.util.effectiveMediaDateMillis
import com.linz.smartgallery.domain.util.formatBytes
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class GalleryDestination { ALL, ALBUMS }
enum class MediaFilter { ALL, IMAGES, VIDEOS, GIFS }
enum class PeriodFilter { ANY, TODAY, LAST_7_DAYS, LAST_30_DAYS, THIS_YEAR }
enum class AlbumSortMode {
    NAME_ASC,
    NAME_DESC,
    SIZE_DESC,
    SIZE_ASC,
    ITEM_COUNT_DESC,
    ITEM_COUNT_ASC,
    RECENT_DESC,
    RECENT_ASC,
}

sealed interface GalleryScope {
    data object AllMedia : GalleryScope
    data class Album(val key: String, val name: String) : GalleryScope
}

@Immutable
data class GalleryQuery(
    val scope: GalleryScope = GalleryScope.AllMedia,
    val mediaFilter: MediaFilter = MediaFilter.ALL,
    val periodFilter: PeriodFilter = PeriodFilter.ANY,
    val search: String = "",
)

@Immutable
data class AlbumSummary(
    val key: String,
    val name: String,
    val relativePath: String?,
    val itemCount: Int,
    val totalSizeBytes: Long,
    val unknownSizeCount: Int,
    val latestDateMillis: Long?,
    val cover: MediaItem,
)

@Immutable
data class SelectionDetails(
    val totalCount: Int,
    val totalSizeBytes: Long,
    val unknownSizeCount: Int,
    val imageCount: Int,
    val videoCount: Int,
    val gifCount: Int,
    val oldestDateMillis: Long?,
    val newestDateMillis: Long?,
    val folderCount: Int,
    val commonFolder: String?,
    val commonMimeType: String?,
)

object GalleryPresentation {
    fun filter(
        items: List<MediaItem>,
        query: GalleryQuery,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): List<MediaItem> {
        val normalizedSearch = query.search.trim().lowercase(Locale.ROOT)
        val earliest = periodStart(query.periodFilter, nowMillis, zoneId)
        return items.filter { item ->
            inScope(item, query.scope) &&
                matchesType(item, query.mediaFilter) &&
                matchesPeriod(item, earliest) &&
                (normalizedSearch.isEmpty() || item.displayName.orEmpty().lowercase(Locale.ROOT).contains(normalizedSearch))
        }
    }

    fun albums(
        items: List<MediaItem>,
        sortMode: AlbumSortMode = AlbumSortMode.RECENT_DESC,
    ): List<AlbumSummary> =
        items.groupBy(::albumKey).mapNotNull { (key, albumItems) ->
            val cover = albumItems.maxWithOrNull(compareBy<MediaItem> { effectiveDate(it) }.thenBy { it.id })
                ?: return@mapNotNull null
            AlbumSummary(
                key = key,
                name = albumName(cover),
                relativePath = cover.relativePath,
                itemCount = albumItems.size,
                totalSizeBytes = albumItems.sumOf { it.sizeBytes ?: 0L },
                unknownSizeCount = albumItems.count { it.sizeBytes == null },
                latestDateMillis = effectiveDate(cover).takeIf { it != Long.MIN_VALUE },
                cover = cover,
            )
        }.sortedWith(albumComparator(sortMode))

    fun sortAlbums(albums: List<AlbumSummary>, sortMode: AlbumSortMode): List<AlbumSummary> =
        albums.sortedWith(albumComparator(sortMode))

    fun selectionDetails(items: Iterable<MediaItem>): SelectionDetails {
        val selected = items.toList()
        val dated = selected.map(::effectiveDate).filter { it != Long.MIN_VALUE }
        val folders = selected.map(::albumKey).toSet()
        val folderNames = selected.map(::albumName).distinct()
        val mimeTypes = selected.mapNotNull(MediaItem::mimeType).distinct()
        return SelectionDetails(
            totalCount = selected.size,
            totalSizeBytes = selected.sumOf { it.sizeBytes ?: 0L },
            unknownSizeCount = selected.count { it.sizeBytes == null },
            imageCount = selected.count { it.mediaType == MediaType.IMAGE && !isGif(it) },
            videoCount = selected.count { it.mediaType == MediaType.VIDEO },
            gifCount = selected.count(::isGif),
            oldestDateMillis = dated.minOrNull(),
            newestDateMillis = dated.maxOrNull(),
            folderCount = folders.size,
            commonFolder = folderNames.singleOrNull().takeIf { folders.size == 1 },
            commonMimeType = mimeTypes.singleOrNull()?.takeIf { common -> selected.isNotEmpty() && selected.all { it.mimeType == common } },
        )
    }

    fun fastScrollLabel(
        item: MediaItem,
        groupingMode: GroupingMode,
        sortingMode: SortingMode,
        locale: Locale = Locale.getDefault(),
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): String {
        if (groupingMode == GroupingMode.FOLDER) return albumName(item)
        return when (sortingMode) {
            SortingMode.LARGEST, SortingMode.SMALLEST -> item.sizeBytes?.let { formatBytes(it, locale) } ?: "Tamanho desconhecido"
            SortingMode.NAME_ASC, SortingMode.NAME_DESC -> item.displayName?.firstOrNull()?.uppercase(locale) ?: "#"
            SortingMode.NEWEST, SortingMode.OLDEST -> {
                val millis = effectiveDate(item)
                if (millis == Long.MIN_VALUE) "Sem data" else Instant.ofEpochMilli(millis).atZone(zoneId)
                    .format(DateTimeFormatter.ofPattern(if (groupingMode == GroupingMode.YEAR) "yyyy" else "dd MMM yyyy", locale))
            }
        }
    }

    fun albumKey(item: MediaItem): String = item.bucketId?.takeIf(String::isNotBlank)
        ?: item.relativePath?.trimEnd('/')?.takeIf(String::isNotBlank)
        ?: item.bucketName?.takeIf(String::isNotBlank)
        ?: "unknown"

    fun albumName(item: MediaItem): String = item.bucketName?.takeIf(String::isNotBlank)
        ?: item.relativePath?.trimEnd('/')?.substringAfterLast('/')?.takeIf(String::isNotBlank)
        ?: "Sem álbum"

    fun isGif(item: MediaItem): Boolean = item.mimeType.equals("image/gif", ignoreCase = true) ||
        (item.mimeType.isNullOrBlank() && item.displayName?.endsWith(".gif", ignoreCase = true) == true)

    private fun inScope(item: MediaItem, scope: GalleryScope): Boolean = when (scope) {
        GalleryScope.AllMedia -> true
        is GalleryScope.Album -> albumKey(item) == scope.key
    }

    private fun matchesType(item: MediaItem, filter: MediaFilter): Boolean = when (filter) {
        MediaFilter.ALL -> true
        MediaFilter.IMAGES -> item.mediaType == MediaType.IMAGE && !isGif(item)
        MediaFilter.VIDEOS -> item.mediaType == MediaType.VIDEO
        MediaFilter.GIFS -> isGif(item)
    }

    private fun matchesPeriod(item: MediaItem, earliest: Long?): Boolean =
        earliest == null || effectiveDate(item).let { it != Long.MIN_VALUE && it >= earliest }

    private fun periodStart(filter: PeriodFilter, nowMillis: Long, zoneId: ZoneId): Long? {
        val today = Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate()
        val date = when (filter) {
            PeriodFilter.ANY -> return null
            PeriodFilter.TODAY -> today
            PeriodFilter.LAST_7_DAYS -> today.minusDays(6)
            PeriodFilter.LAST_30_DAYS -> today.minusDays(29)
            PeriodFilter.THIS_YEAR -> LocalDate.of(today.year, 1, 1)
        }
        return date.atStartOfDay(zoneId).toInstant().toEpochMilli()
    }

    private fun effectiveDate(item: MediaItem): Long = effectiveMediaDateMillis(
        item.dateTakenMillis,
        item.dateAddedMillis,
        item.dateModifiedMillis,
    )

    private fun albumComparator(mode: AlbumSortMode): Comparator<AlbumSummary> {
        val name = compareBy<AlbumSummary> { it.name.lowercase(Locale.ROOT) }.thenBy { it.key }
        return when (mode) {
            AlbumSortMode.NAME_ASC -> name
            AlbumSortMode.NAME_DESC -> name.reversed()
            AlbumSortMode.SIZE_DESC -> compareByDescending<AlbumSummary> { it.totalSizeBytes }.then(name)
            AlbumSortMode.SIZE_ASC -> compareBy<AlbumSummary> { it.totalSizeBytes }.then(name)
            AlbumSortMode.ITEM_COUNT_DESC -> compareByDescending<AlbumSummary> { it.itemCount }.then(name)
            AlbumSortMode.ITEM_COUNT_ASC -> compareBy<AlbumSummary> { it.itemCount }.then(name)
            // Recency is the effective date of the newest media in each album.
            AlbumSortMode.RECENT_DESC -> compareByDescending<AlbumSummary> { it.latestDateMillis ?: Long.MIN_VALUE }.then(name)
            AlbumSortMode.RECENT_ASC -> compareBy<AlbumSummary> { it.latestDateMillis ?: Long.MIN_VALUE }.then(name)
        }
    }
}
