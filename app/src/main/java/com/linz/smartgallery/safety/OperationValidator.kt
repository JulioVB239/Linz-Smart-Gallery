package com.linz.smartgallery.safety

import android.util.Log
import com.linz.smartgallery.operations.ExpectedMediaState
import com.linz.smartgallery.operations.MediaOperationRequest
import com.linz.smartgallery.operations.MediaOperationType
import com.linz.smartgallery.operations.OperationFailure
import com.linz.smartgallery.operations.OperationFailureCode
import com.linz.smartgallery.operations.OperationSubject
import com.linz.smartgallery.operations.OperationValidationResult
import com.linz.smartgallery.operations.ValidatedMediaOperation

interface MediaOperationAuthority {
    suspend fun revalidate(
        subjects: List<OperationSubject>,
        expectedState: ExpectedMediaState,
    ): Map<String, OperationSubject>

    suspend fun conflictingNames(
        destinationRelativePath: String,
        subjects: List<OperationSubject>,
        desiredNames: List<String>,
    ): Set<String>
}

class OperationValidator(
    private val authority: MediaOperationAuthority,
) {
    suspend fun validate(request: MediaOperationRequest): OperationValidationResult {
        val structuralFailures = validateStructure(request)
        if (structuralFailures.isNotEmpty()) return OperationValidationResult.Invalid(structuralFailures)

        val expectedState = if (request.type == MediaOperationType.RESTORE_FROM_TRASH) {
            ExpectedMediaState.TRASHED
        } else {
            ExpectedMediaState.ACTIVE
        }
        val current = authority.revalidate(request.subjects, expectedState)
        val failures = mutableListOf<OperationFailure>()
        val validated = request.subjects.mapNotNull { selected ->
            val actual = current[selected.contentUri]
            when {
                actual == null -> {
                    failures += failure(selected, OperationFailureCode.NOT_FOUND, "A mídia não está mais disponível.")
                    null
                }
                !sameIdentityAndMetadata(selected, actual) -> {
                    logStale(
                        "Stale media rejected: id=${selected.id == actual.id}, " +
                            "uri=${selected.contentUri == actual.contentUri}, " +
                            "type=${selected.mediaType == actual.mediaType}, " +
                            "displayName=${selected.displayName == actual.displayName}, " +
                            "mime=${selected.mimeType == actual.mimeType}, size=${selected.sizeBytes == actual.sizeBytes}, " +
                            "modified=${selected.dateModifiedMillis == actual.dateModifiedMillis} " +
                            "(${selected.dateModifiedMillis}/${actual.dateModifiedMillis}), " +
                            "path=${normalizeRelativePath(selected.relativePath) == normalizeRelativePath(actual.relativePath)}",
                    )
                    failures += failure(selected, OperationFailureCode.STALE_DATA, "A mídia foi alterada desde a seleção.")
                    null
                }
                else -> actual
            }
        }
        if (failures.isNotEmpty()) return OperationValidationResult.Invalid(failures)

        if (request.type in setOf(MediaOperationType.RENAME, MediaOperationType.MOVE, MediaOperationType.COPY) &&
            validated.any { it.displayName.isNullOrBlank() }
        ) {
            return OperationValidationResult.Invalid(
                validated.filter { it.displayName.isNullOrBlank() }
                    .map { failure(it, OperationFailureCode.INVALID_NAME, "A mídia não possui um nome válido.") },
            )
        }
        if (request.type == MediaOperationType.RENAME && normalizeRelativePath(validated.single().relativePath) == null) {
            return OperationValidationResult.Invalid(
                listOf(failure(validated.single(), OperationFailureCode.PROTECTED_DESTINATION, "A pasta atual não pôde ser validada.")),
            )
        }

        val resolvedName = if (request.type == MediaOperationType.RENAME) {
            when (val name = resolveRenamedDisplayName(validated.single().displayName, request.requestedDisplayName.orEmpty())) {
                is RenameValidation.Valid -> name.displayName
                is RenameValidation.Invalid -> return OperationValidationResult.Invalid(
                    listOf(failure(validated.single(), OperationFailureCode.INVALID_NAME, name.message)),
                )
            }
        } else null

        val destination = request.destinationRelativePath?.let(::normalizeRelativePath)
        if (request.type in destinationOperations && destination == null) {
            return OperationValidationResult.Invalid(
                listOf(failure(null, OperationFailureCode.PROTECTED_DESTINATION, "Escolha uma pasta de mídia válida.")),
            )
        }

        val desiredNames = when (request.type) {
            MediaOperationType.RENAME -> listOf(requireNotNull(resolvedName))
            MediaOperationType.MOVE, MediaOperationType.COPY -> validated.map { it.displayName.orEmpty() }
            else -> emptyList()
        }
        val conflictDestination = when (request.type) {
            MediaOperationType.RENAME -> validated.single().relativePath?.let(::normalizeRelativePath)
            MediaOperationType.MOVE, MediaOperationType.COPY -> destination
            else -> null
        }
        if (conflictDestination != null && desiredNames.isNotEmpty()) {
            val conflicts = authority.conflictingNames(conflictDestination, validated, desiredNames)
            if (conflicts.isNotEmpty()) {
                return OperationValidationResult.Invalid(
                    validated.filter { subject ->
                        val desired = if (request.type == MediaOperationType.RENAME) resolvedName else subject.displayName
                        desired != null && conflicts.any { it.equals(desired, ignoreCase = true) }
                    }.map { failure(it, OperationFailureCode.NAME_CONFLICT, "Já existe uma mídia com esse nome no destino.") },
                )
            }
        }

        return OperationValidationResult.Valid(
            ValidatedMediaOperation(
                type = request.type,
                subjects = validated,
                destinationRelativePath = destination,
                resolvedDisplayName = resolvedName,
                totalKnownSizeBytes = validated.sumOf { it.sizeBytes ?: 0L },
                unknownSizeCount = validated.count { it.sizeBytes == null },
                commonOrigin = validated.map { it.relativePath?.let(::normalizeRelativePath) }.distinct().singleOrNull(),
            ),
        )
    }

    private fun validateStructure(request: MediaOperationRequest): List<OperationFailure> = buildList {
        if (request.subjects.isEmpty()) {
            add(failure(null, OperationFailureCode.INVALID_REQUEST, "Nenhuma mídia foi selecionada."))
        }
        if (request.subjects.map(OperationSubject::contentUri).distinct().size != request.subjects.size) {
            add(failure(null, OperationFailureCode.INVALID_REQUEST, "A seleção contém mídias duplicadas."))
        }
        if (request.type == MediaOperationType.RENAME && request.subjects.size != 1) {
            add(failure(null, OperationFailureCode.INVALID_REQUEST, "Renomear exige exatamente uma mídia."))
        }
    }

    companion object {
        private const val TAG = "OperationValidator"

        private fun logStale(message: String) {
            // android.util.Log is not available in local JVM tests.
            runCatching { Log.w(TAG, message) }
        }
        private val destinationOperations = setOf(MediaOperationType.MOVE, MediaOperationType.COPY)

        fun sameIdentityAndMetadata(selected: OperationSubject, actual: OperationSubject): Boolean =
            selected.id == actual.id &&
                selected.contentUri == actual.contentUri &&
                selected.mediaType == actual.mediaType &&
                selected.displayName == actual.displayName &&
                selected.mimeType == actual.mimeType &&
                selected.sizeBytes == actual.sizeBytes &&
                selected.dateModifiedMillis == actual.dateModifiedMillis &&
                normalizeRelativePath(selected.relativePath) == normalizeRelativePath(actual.relativePath)

        fun normalizeRelativePath(value: String?): String? {
            val normalized = value?.replace('\\', '/')?.trim()?.trimStart('/')?.trimEnd('/')?.takeIf(String::isNotBlank)
                ?: return null
            val lower = normalized.lowercase()
            if (lower == "android" || lower.startsWith("android/data") || lower.startsWith("android/obb")) return null
            if (normalized.split('/').any { it == "." || it == ".." }) return null
            return "$normalized/"
        }

        private fun failure(subject: OperationSubject?, code: OperationFailureCode, message: String) =
            OperationFailure(subject, code, message)
    }
}

sealed interface RenameValidation {
    data class Valid(val displayName: String) : RenameValidation
    data class Invalid(val message: String) : RenameValidation
}

fun resolveRenamedDisplayName(currentDisplayName: String?, requestedName: String): RenameValidation {
    val candidate = requestedName.trim()
    if (candidate.isEmpty()) return RenameValidation.Invalid("O nome não pode ficar vazio.")
    if (candidate == "." || candidate == "..") return RenameValidation.Invalid("Esse nome não é permitido.")
    if (candidate.any { it == '/' || it == '\\' || it == '\u0000' || it.code < 32 }) {
        return RenameValidation.Invalid("O nome contém caracteres não permitidos.")
    }
    if (candidate.endsWith('.') || candidate.endsWith(' ')) {
        return RenameValidation.Invalid("O nome não pode terminar com ponto ou espaço.")
    }
    val currentExtension = currentDisplayName.orEmpty().substringAfterLast('.', "").takeIf(String::isNotBlank)
    val requestedHasExtension = candidate.substringAfterLast('.', "").takeIf(String::isNotBlank) != null && candidate.contains('.')
    val resolved = if (!requestedHasExtension && currentExtension != null) "$candidate.$currentExtension" else candidate
    return RenameValidation.Valid(resolved)
}
