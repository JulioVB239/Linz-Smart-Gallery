package com.linz.smartgallery.operations

import android.app.PendingIntent
import android.os.Build
import android.util.Log
import com.linz.smartgallery.safety.OperationValidator
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

sealed interface OperationExecutionStep {
    data class NeedsAndroidConsent(
        val pendingIntent: PendingIntent,
        val type: MediaOperationType,
        val batchNumber: Int,
        val batchCount: Int,
        val itemCount: Int,
    ) : OperationExecutionStep

    data class Finished(val result: BatchOperationResult) : OperationExecutionStep
    data class Rejected(val failures: List<OperationFailure>) : OperationExecutionStep
}

class MediaOperationCoordinator(
    private val validator: OperationValidator,
    private val dataSource: MediaStoreOperationDataSource,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    private data class ActiveOperation(
        val operation: ValidatedMediaOperation,
        val chunks: List<List<OperationSubject>>,
        val startedAtNanos: Long,
        var index: Int = 0,
        val results: MutableList<OperationItemResult> = mutableListOf(),
    )

    private val stateLock = Any()
    private var active: ActiveOperation? = null

    suspend fun validate(request: MediaOperationRequest): OperationValidationResult =
        withContext(ioDispatcher) { validator.validate(request) }

    suspend fun begin(operation: ValidatedMediaOperation): OperationExecutionStep {
        synchronized(stateLock) {
            check(active == null) { "Another media operation is already active" }
        }
        if (operation.type != MediaOperationType.COPY && Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return OperationExecutionStep.Rejected(
                operation.subjects.map {
                    OperationFailure(it, OperationFailureCode.UNSUPPORTED_ANDROID_VERSION, "Esta operação segura exige Android 11 ou superior.")
                },
            )
        }
        if (operation.type == MediaOperationType.COPY) {
            return executeCopies(operation)
        }
        val session = ActiveOperation(
            operation = operation,
            chunks = operation.subjects.chunked(CONSENT_BATCH_SIZE),
            startedAtNanos = System.nanoTime(),
        )
        synchronized(stateLock) { active = session }
        return consentFor(session)
    }

    suspend fun resumeAfterAndroidConsent(granted: Boolean): OperationExecutionStep {
        val session = synchronized(stateLock) { active } ?: return OperationExecutionStep.Rejected(
            listOf(OperationFailure(null, OperationFailureCode.INVALID_REQUEST, "Não existe operação aguardando o Android.")),
        )
        val chunk = session.chunks[session.index]
        if (!granted) {
            val pending = session.chunks.drop(session.index).flatten()
            session.results += pending.map {
                OperationItemResult(
                    subject = it,
                    succeeded = false,
                    failure = OperationFailure(it, OperationFailureCode.CANCELLED, "A confirmação do Android foi cancelada."),
                )
            }
            return finish(session)
        }

        val batchResults = withContext(ioDispatcher) {
            when (session.operation.type) {
                MediaOperationType.TRASH,
                MediaOperationType.RESTORE_FROM_TRASH,
                MediaOperationType.DELETE_PERMANENTLY,
                -> dataSource.verifyConsentOperation(session.operation.type, chunk)
                MediaOperationType.RENAME,
                MediaOperationType.MOVE,
                -> dataSource.executeWrite(session.operation, chunk)
                MediaOperationType.COPY -> error("Copy does not use Android consent")
            }
        }
        session.results += batchResults
        session.index++
        return if (session.index < session.chunks.size) consentFor(session) else finish(session)
    }

    fun cancelPending(): BatchOperationResult? {
        val session = synchronized(stateLock) { active.also { active = null } } ?: return null
        val remaining = session.chunks.drop(session.index).flatten().map {
            OperationItemResult(
                subject = it,
                succeeded = false,
                failure = OperationFailure(it, OperationFailureCode.CANCELLED, "Operação cancelada."),
            )
        }
        return BatchOperationResult(
            session.operation.type,
            session.results + remaining,
            elapsedSince(session.startedAtNanos),
        )
    }

    private suspend fun executeCopies(operation: ValidatedMediaOperation): OperationExecutionStep = withContext(ioDispatcher) {
        val started = System.nanoTime()
        val available = dataSource.availableExternalBytes()
        if (available != null && operation.unknownSizeCount == 0 && operation.totalKnownSizeBytes > available) {
            return@withContext OperationExecutionStep.Rejected(
                operation.subjects.map {
                    OperationFailure(it, OperationFailureCode.IO_ERROR, "O espaço disponível parece insuficiente para a cópia.")
                },
            )
        }
        val results = operation.subjects.chunked(COPY_BATCH_SIZE).flatMap { dataSource.executeCopies(operation, it) }
        val result = BatchOperationResult(operation.type, results, elapsedSince(started))
        Log.i(TAG, "Media operation completed: type=${result.type}, success=${result.successCount}, failures=${result.failureCount}, elapsed=${result.elapsedMillis} ms")
        OperationExecutionStep.Finished(result)
    }

    private fun consentFor(session: ActiveOperation): OperationExecutionStep {
        val chunk = session.chunks[session.index]
        val pending = runCatching { dataSource.createConsentRequest(session.operation.type, chunk) }.getOrNull()
        if (pending == null) {
            session.results += chunk.map {
                OperationItemResult(
                    it,
                    false,
                    failure = OperationFailure(it, OperationFailureCode.UNSUPPORTED_ANDROID_VERSION, "O Android não forneceu uma confirmação segura."),
                )
            }
            session.index++
            return if (session.index < session.chunks.size) consentFor(session) else finish(session)
        }
        return OperationExecutionStep.NeedsAndroidConsent(
            pendingIntent = pending,
            type = session.operation.type,
            batchNumber = session.index + 1,
            batchCount = session.chunks.size,
            itemCount = chunk.size,
        )
    }

    private fun finish(session: ActiveOperation): OperationExecutionStep.Finished {
        synchronized(stateLock) { if (active === session) active = null }
        val result = BatchOperationResult(session.operation.type, session.results.toList(), elapsedSince(session.startedAtNanos))
        Log.i(TAG, "Media operation completed: type=${result.type}, success=${result.successCount}, failures=${result.failureCount}, elapsed=${result.elapsedMillis} ms")
        return OperationExecutionStep.Finished(result)
    }

    private companion object {
        const val CONSENT_BATCH_SIZE = 100
        const val COPY_BATCH_SIZE = 16
        const val TAG = "MediaOperations"
        fun elapsedSince(startedAtNanos: Long): Long = (System.nanoTime() - startedAtNanos) / 1_000_000L
    }
}
