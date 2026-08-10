package com.linz.smartgallery.domain.gallery

import androidx.compose.runtime.Immutable
import com.linz.smartgallery.domain.model.MediaItem
import com.linz.smartgallery.domain.util.effectiveMediaDateMillis
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class GroupingMode { NONE, YEAR, MONTH, DAY, FOLDER }
enum class SortingMode { NEWEST, OLDEST, LARGEST, SMALLEST, NAME_ASC, NAME_DESC }

@Immutable
data class MediaGroup(
    val key: String,
    val title: String,
    val items: List<MediaItem>,
    val totalSizeBytes: Long,
    val unknownSizeCount: Int,
)

@Immutable
data class OrganizedGallery(
    val groupingMode: GroupingMode,
    val sortingMode: SortingMode,
    val groups: List<MediaGroup>,
    val orderedItems: List<MediaItem>,
)

object GalleryOrganizer {
    fun loadedOrder(items: List<MediaItem>): OrganizedGallery = OrganizedGallery(
        groupingMode = GroupingMode.NONE,
        sortingMode = SortingMode.NEWEST,
        groups = listOf(
            MediaGroup(
                key = "loaded",
                title = "Biblioteca",
                items = items,
                totalSizeBytes = items.sumOf { it.sizeBytes ?: 0L },
                unknownSizeCount = items.count { it.sizeBytes == null },
            ),
        ),
        orderedItems = items,
    )

    fun organize(
        items: List<MediaItem>,
        groupingMode: GroupingMode,
        sortingMode: SortingMode,
        zoneId: ZoneId = ZoneId.systemDefault(),
        locale: Locale = Locale.getDefault(),
    ): OrganizedGallery {
        val buckets = items.groupBy { groupingKey(it, groupingMode, zoneId) }
        val keys = buckets.keys.sortedWith(groupComparator(groupingMode))
        val itemComparator = itemComparator(sortingMode)
        val groups = keys.map { key ->
            val sortedItems = buckets.getValue(key).sortedWith(itemComparator)
            MediaGroup(
                key = key,
                title = groupTitle(key, groupingMode, locale),
                items = sortedItems,
                totalSizeBytes = sortedItems.sumOf { it.sizeBytes ?: 0L },
                unknownSizeCount = sortedItems.count { it.sizeBytes == null },
            )
        }
        return OrganizedGallery(
            groupingMode = groupingMode,
            sortingMode = sortingMode,
            groups = groups,
            orderedItems = groups.flatMap(MediaGroup::items),
        )
    }

    private fun groupingKey(item: MediaItem, mode: GroupingMode, zoneId: ZoneId): String {
        if (mode == GroupingMode.NONE) return "all"
        if (mode == GroupingMode.FOLDER) {
            return item.bucketName?.takeIf(String::isNotBlank)
                ?: item.relativePath?.trimEnd('/')?.takeIf(String::isNotBlank)
                ?: "Sem pasta"
        }
        val millis = effectiveMediaDateMillis(
            item.dateTakenMillis,
            item.dateAddedMillis,
            item.dateModifiedMillis,
        )
        if (millis == Long.MIN_VALUE) return "undated"
        val date = Instant.ofEpochMilli(millis).atZone(zoneId).toLocalDate()
        return when (mode) {
            GroupingMode.YEAR -> "%04d".format(Locale.ROOT, date.year)
            GroupingMode.MONTH -> "%04d-%02d".format(Locale.ROOT, date.year, date.monthValue)
            GroupingMode.DAY -> date.toString()
            GroupingMode.NONE, GroupingMode.FOLDER -> error("Unsupported grouping mode $mode")
        }
    }

    private fun groupTitle(key: String, mode: GroupingMode, locale: Locale): String {
        if (key == "undated") return "Sem data"
        if (mode == GroupingMode.MONTH) {
            val date = java.time.YearMonth.parse(key)
            return date.format(DateTimeFormatter.ofPattern("MMMM yyyy", locale))
                .replaceFirstChar { if (it.isLowerCase()) it.titlecase(locale) else it.toString() }
        }
        if (mode == GroupingMode.DAY) {
            return java.time.LocalDate.parse(key)
                .format(DateTimeFormatter.ofPattern("dd MMMM yyyy", locale))
        }
        return if (mode == GroupingMode.NONE) "Biblioteca" else key
    }

    private fun groupComparator(mode: GroupingMode): Comparator<String> = when (mode) {
        GroupingMode.YEAR, GroupingMode.MONTH, GroupingMode.DAY ->
            compareByDescending<String> { it != "undated" }.thenByDescending { it }
        GroupingMode.FOLDER -> compareBy(String.CASE_INSENSITIVE_ORDER) { it }
        GroupingMode.NONE -> Comparator { _, _ -> 0 }
    }

    private fun itemComparator(mode: SortingMode): Comparator<MediaItem> = when (mode) {
        SortingMode.NEWEST -> compareBy<MediaItem> { effectiveDate(it) == Long.MIN_VALUE }
            .thenByDescending(::effectiveDate).thenByDescending(MediaItem::id)
        SortingMode.OLDEST -> compareBy<MediaItem> { effectiveDate(it) == Long.MIN_VALUE }
            .thenBy(::effectiveDate).thenBy(MediaItem::id)
        SortingMode.LARGEST -> compareBy<MediaItem> { it.sizeBytes == null }
            .thenByDescending { it.sizeBytes ?: Long.MIN_VALUE }.thenByDescending(MediaItem::id)
        SortingMode.SMALLEST -> compareBy<MediaItem> { it.sizeBytes == null }
            .thenBy { it.sizeBytes ?: Long.MAX_VALUE }.thenBy(MediaItem::id)
        SortingMode.NAME_ASC -> compareBy<MediaItem> { it.displayName == null }
            .thenBy(String.CASE_INSENSITIVE_ORDER) { it.displayName ?: "" }.thenBy(MediaItem::id)
        SortingMode.NAME_DESC -> compareBy<MediaItem> { it.displayName == null }
            .thenByDescending(String.CASE_INSENSITIVE_ORDER) { it.displayName ?: "" }
            .thenByDescending(MediaItem::id)
    }

    private fun effectiveDate(item: MediaItem): Long = effectiveMediaDateMillis(
        item.dateTakenMillis,
        item.dateAddedMillis,
        item.dateModifiedMillis,
    )
}
