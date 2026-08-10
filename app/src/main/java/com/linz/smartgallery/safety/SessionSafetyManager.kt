package com.linz.smartgallery.safety

import com.linz.smartgallery.operations.MediaOperationType

class SessionSafetyManager {
    private val suppressedInternalConfirmations = mutableSetOf<MediaOperationType>()

    @Synchronized
    fun suppressInternalConfirmationForSession(type: MediaOperationType) {
        if (canSuppress(type)) suppressedInternalConfirmations += type
    }

    @Synchronized
    fun shouldAskInternalConfirmation(type: MediaOperationType): Boolean =
        !canSuppress(type) || type !in suppressedInternalConfirmations

    @Synchronized
    fun reset() = suppressedInternalConfirmations.clear()

    companion object {
        fun canSuppress(type: MediaOperationType): Boolean = type in setOf(
            MediaOperationType.TRASH,
            MediaOperationType.MOVE,
            MediaOperationType.COPY,
        )
    }
}

