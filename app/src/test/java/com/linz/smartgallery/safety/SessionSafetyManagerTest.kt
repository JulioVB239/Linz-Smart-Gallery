package com.linz.smartgallery.safety

import com.linz.smartgallery.operations.MediaOperationType
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionSafetyManagerTest {
    @Test
    fun `suppression is session-only and never weakens permanent delete`() {
        val manager = SessionSafetyManager()
        manager.suppressInternalConfirmationForSession(MediaOperationType.TRASH)
        manager.suppressInternalConfirmationForSession(MediaOperationType.DELETE_PERMANENTLY)

        assertFalse(manager.shouldAskInternalConfirmation(MediaOperationType.TRASH))
        assertTrue(manager.shouldAskInternalConfirmation(MediaOperationType.DELETE_PERMANENTLY))

        manager.reset()
        assertTrue(manager.shouldAskInternalConfirmation(MediaOperationType.TRASH))
    }
}

