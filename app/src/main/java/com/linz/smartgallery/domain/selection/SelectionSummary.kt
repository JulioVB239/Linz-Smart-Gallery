package com.linz.smartgallery.domain.selection

data class SelectionSummary(
    val count: Int,
    val knownSizeBytes: Long,
    val unknownSizeCount: Int,
)

fun calculateSelectionSummary(sizes: Iterable<Long?>): SelectionSummary {
    var count = 0
    var knownSizeBytes = 0L
    var unknownSizeCount = 0
    sizes.forEach { size ->
        count++
        if (size == null) unknownSizeCount++ else knownSizeBytes += size.coerceAtLeast(0L)
    }
    return SelectionSummary(count, knownSizeBytes, unknownSizeCount)
}
