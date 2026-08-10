package com.linz.smartgallery.safety

import com.linz.smartgallery.domain.model.MediaType
import com.linz.smartgallery.operations.ExpectedMediaState
import com.linz.smartgallery.operations.MediaOperationRequest
import com.linz.smartgallery.operations.MediaOperationType
import com.linz.smartgallery.operations.OperationFailureCode
import com.linz.smartgallery.operations.OperationSubject
import com.linz.smartgallery.operations.OperationValidationResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OperationValidatorTest {
    @Test
    fun `rejects stale metadata instead of trusting selection`() = kotlinx.coroutines.runBlocking {
        val selected = subject(name = "before.jpg", modified = 1_000L)
        val authority = FakeAuthority(mapOf(selected.contentUri to selected.copy(displayName = "after.jpg", dateModifiedMillis = 2_000L)))

        val result = OperationValidator(authority).validate(MediaOperationRequest(MediaOperationType.TRASH, listOf(selected)))

        assertTrue(result is OperationValidationResult.Invalid)
        assertEquals(OperationFailureCode.STALE_DATA, (result as OperationValidationResult.Invalid).failures.single().code)
    }

    @Test
    fun `rename preserves extension and rejects conflict`() = kotlinx.coroutines.runBlocking {
        val selected = subject(name = "photo.jpg")
        val authority = FakeAuthority(mapOf(selected.contentUri to selected), conflicts = setOf("holiday.jpg"))

        val result = OperationValidator(authority).validate(
            MediaOperationRequest(MediaOperationType.RENAME, listOf(selected), requestedDisplayName = "holiday"),
        )

        assertEquals(OperationFailureCode.NAME_CONFLICT, (result as OperationValidationResult.Invalid).failures.single().code)
    }

    @Test
    fun `rename preserves extension when request omits it`() = kotlinx.coroutines.runBlocking {
        val selected = subject(name = "photo.jpg")
        val result = OperationValidator(FakeAuthority(mapOf(selected.contentUri to selected))).validate(
            MediaOperationRequest(MediaOperationType.RENAME, listOf(selected), requestedDisplayName = "holiday"),
        ) as OperationValidationResult.Valid

        assertEquals("holiday.jpg", result.operation.resolvedDisplayName)
    }

    @Test
    fun `validates safe normalized move destination`() = kotlinx.coroutines.runBlocking {
        val selected = subject(name = "photo.jpg")
        val result = OperationValidator(FakeAuthority(mapOf(selected.contentUri to selected))).validate(
            MediaOperationRequest(MediaOperationType.MOVE, listOf(selected), destinationRelativePath = "/Pictures/Viagem"),
        ) as OperationValidationResult.Valid

        assertEquals("Pictures/Viagem/", result.operation.destinationRelativePath)
        assertEquals(42L, result.operation.totalKnownSizeBytes)
    }

    @Test
    fun `rejects protected Android destination`() = kotlinx.coroutines.runBlocking {
        val selected = subject(name = "photo.jpg")
        val result = OperationValidator(FakeAuthority(mapOf(selected.contentUri to selected))).validate(
            MediaOperationRequest(MediaOperationType.COPY, listOf(selected), destinationRelativePath = "Android/data/private"),
        ) as OperationValidationResult.Invalid

        assertEquals(OperationFailureCode.PROTECTED_DESTINATION, result.failures.single().code)
    }

    private class FakeAuthority(
        private val current: Map<String, OperationSubject>,
        private val conflicts: Set<String> = emptySet(),
    ) : MediaOperationAuthority {
        override suspend fun revalidate(subjects: List<OperationSubject>, expectedState: ExpectedMediaState) = current
        override suspend fun conflictingNames(
            destinationRelativePath: String,
            subjects: List<OperationSubject>,
            desiredNames: List<String>,
        ) = conflicts
    }

    private fun subject(name: String, modified: Long = 1_000L) = OperationSubject(
        id = 1L,
        contentUri = "content://media/external/images/media/1",
        mediaType = MediaType.IMAGE,
        displayName = name,
        mimeType = "image/jpeg",
        sizeBytes = 42L,
        dateModifiedMillis = modified,
        relativePath = "DCIM/Camera/",
    )
}
