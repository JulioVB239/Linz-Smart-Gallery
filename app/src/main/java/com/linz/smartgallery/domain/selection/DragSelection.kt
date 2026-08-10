package com.linz.smartgallery.domain.selection

enum class DragSelectionMode { SELECT, DESELECT }

class DragSelectionSession(
    val mode: DragSelectionMode,
) {
    private val visited = mutableSetOf<String>()

    fun visit(key: String): Boolean = visited.add(key)

    val visitedCount: Int get() = visited.size
}
fun dragSelectionMode(startedSelected: Boolean): DragSelectionMode =
    if (startedSelected) DragSelectionMode.DESELECT else DragSelectionMode.SELECT
