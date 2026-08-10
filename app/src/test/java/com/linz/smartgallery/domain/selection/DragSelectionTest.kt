package com.linz.smartgallery.domain.selection

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DragSelectionTest {
    @Test
    fun `one gesture processes each key once`() {
        val session = DragSelectionSession(DragSelectionMode.SELECT)
        assertTrue(session.visit("a"))
        assertTrue(session.visit("b"))
        assertFalse(session.visit("a"))
        assertEquals(2, session.visitedCount)
    }

    @Test
    fun `selected start enters deselect mode`() {
        assertEquals(DragSelectionMode.DESELECT, dragSelectionMode(startedSelected = true))
        assertEquals(DragSelectionMode.SELECT, dragSelectionMode(startedSelected = false))
    }

    @Test
    fun `large drag selection keeps one decision for one hundred items`() {
        val session = DragSelectionSession(DragSelectionMode.SELECT)
        repeat(100) { index -> assertTrue(session.visit("media-$index")) }
        repeat(100) { index -> assertFalse(session.visit("media-$index")) }
        assertEquals(100, session.visitedCount)
    }
}
