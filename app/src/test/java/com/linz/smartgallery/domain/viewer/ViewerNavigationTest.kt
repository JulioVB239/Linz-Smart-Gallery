package com.linz.smartgallery.domain.viewer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ViewerNavigationTest {
    @Test fun `navigates between items without crossing boundaries`() {
        assertEquals(4, adjacentViewerIndex(3, 1, 10))
        assertEquals(2, adjacentViewerIndex(3, -1, 10))
        assertNull(adjacentViewerIndex(0, -1, 10))
        assertNull(adjacentViewerIndex(9, 1, 10))
        assertNull(adjacentViewerIndex(0, 1, 0))
    }
}
