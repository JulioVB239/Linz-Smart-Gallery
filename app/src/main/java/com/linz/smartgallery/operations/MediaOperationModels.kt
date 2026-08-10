package com.linz.smartgallery.operations

import androidx.compose.runtime.Immutable
import com.linz.smartgallery.domain.model.MediaItem
import com.linz.smartgallery.domain.model.MediaType

enum class MediaOperationType {
    TRASH,
    RESTORE_FROM_TRASH,
    DELETE_PERMANENTLY,
    RENAME,
    MOVE,
    COPY,
}

enum class ExpectedMediaState { ACTIVE, TRASHED }

@Immutable
data class OperationSubject(
    val id: Long,
    val contentUri: String,
    val mediaType: MediaType,
    val displayName: String?,
    val mimeType: String?,
    val sizeBytes: Long?,
    val dateModifiedMillis: Long?,
    val relativePath: String?,
    val isTrashed: Boolean = false,
)

fun MediaItem.toOperationSubject(): OperationSubject = OperationSubject(
    id = id,
    contentUri = uri.toString(),
    mediaType = mediaType,
    displayName = displayName,
    mimeType = mimeType,
    sizeBytes = sizeBytes,
    dateModifiedMillis = dateModifiedMillis,
    relativePath = relativePath,
)

@Immutable
data class MediaOperationRequest(
    val type: MediaOperationType,
    val subjects: List<OperationSubject>,
    val destinationRelativePath: String? = null,
    val requestedDisplayName: String? = null,
)

enum class OperationFailureCode {
    INVALID_REQUEST,
    NOT_FOUND,
    STALE_DATA,
    NAME_CONFLICT,
    INVALID_NAME,
    PROTECTED_DESTINATION,
    PERMISSION_DENIED,
    CANCELLED,
    IO_ERROR,
    VERIFICATION_FAILED,
    UNSUPPORTED_ANDROID_VERSION,
}

@Immutable
data class OperationFailure(
    val subject: OperationSubject?,
    val code: OperationFailureCode,
    val message: String,
)

@Immutable
data class ValidatedMediaOperation(
    val type: MediaOperationType,
    val subjects: List<OperationSubject>,
    val destinationRelativePath: String?,
    val resolvedDisplayName: String?,
    val totalKnownSizeBytes: Long,
    val unknownSizeCount: Int,
    val commonOrigin: String?,
)

sealed interface OperationValidationResult {
    data class Valid(val operation: ValidatedMediaOperation) : OperationValidationResult
    data class Invalid(val failures: List<OperationFailure>) : OperationValidationResult
}

@Immutable
data class OperationItemResult(
    val subject: OperationSubject,
    val succeeded: Boolean,
    val resultingSubject: OperationSubject? = null,
    val failure: OperationFailure? = null,
)

@Immutable
data class BatchOperationResult(
    val type: MediaOperationType,
    val items: List<OperationItemResult>,
    val elapsedMillis: Long,
) {
    val successCount: Int get() = items.count(OperationItemResult::succeeded)
    val failureCount: Int get() = items.size - successCount
    val successfulSubjects: List<OperationSubject> get() = items.mapNotNull(OperationItemResult::resultingSubject)
}

