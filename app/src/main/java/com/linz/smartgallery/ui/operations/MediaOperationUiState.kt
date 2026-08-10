package com.linz.smartgallery.ui.operations

import androidx.compose.runtime.Immutable
import com.linz.smartgallery.operations.BatchOperationResult
import com.linz.smartgallery.operations.MediaOperationType
import com.linz.smartgallery.operations.OperationFailure
import com.linz.smartgallery.operations.ValidatedMediaOperation

sealed interface MediaOperationUiState {
    data object Idle : MediaOperationUiState

    data class Validating(val type: MediaOperationType, val itemCount: Int) : MediaOperationUiState

    @Immutable
    data class Confirming(
        val operation: ValidatedMediaOperation,
        val maySuppressForSession: Boolean,
    ) : MediaOperationUiState

    data class AwaitingAndroid(
        val type: MediaOperationType,
        val batchNumber: Int,
        val batchCount: Int,
        val itemCount: Int,
    ) : MediaOperationUiState

    data class Running(val type: MediaOperationType, val itemCount: Int) : MediaOperationUiState
    data class Completed(val result: BatchOperationResult) : MediaOperationUiState
    data class Rejected(val failures: List<OperationFailure>) : MediaOperationUiState
}
