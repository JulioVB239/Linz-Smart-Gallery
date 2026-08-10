package com.linz.smartgallery.operations

import com.linz.smartgallery.domain.model.MediaType
import org.junit.Assert.assertEquals
import org.junit.Test

class BatchOperationResultTest {
    @Test
    fun `reports partial success without pretending rollback`() {
        val first = subject(1)
        val second = subject(2)
        val result = BatchOperationResult(
            MediaOperationType.COPY,
            listOf(
                OperationItemResult(first, true, first.copy(contentUri = "copy://1")),
                OperationItemResult(second, false, failure = OperationFailure(second, OperationFailureCode.IO_ERROR, "failed")),
            ),
            elapsedMillis = 10,
        )

        assertEquals(1, result.successCount)
        assertEquals(1, result.failureCount)
        assertEquals("copy://1", result.successfulSubjects.single().contentUri)
    }

    private fun subject(id: Long) = OperationSubject(
        id,
        "content://media/$id",
        MediaType.IMAGE,
        "LINZ_TEST_$id.jpg",
        "image/jpeg",
        10L,
        1L,
        "Pictures/LINZ_TEST/",
    )
}

