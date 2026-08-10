package com.linz.smartgallery.operations

import android.app.PendingIntent
import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.StatFs
import android.provider.MediaStore
import android.util.Log
import com.linz.smartgallery.domain.model.MediaType
import com.linz.smartgallery.domain.util.unixSecondsToMillisOrNull
import com.linz.smartgallery.safety.MediaOperationAuthority
import com.linz.smartgallery.safety.OperationValidator
import java.io.IOException

class MediaStoreOperationDataSource(context: Context) : MediaOperationAuthority {
    private val resolver: ContentResolver = context.applicationContext.contentResolver

    override suspend fun revalidate(
        subjects: List<OperationSubject>,
        expectedState: ExpectedMediaState,
    ): Map<String, OperationSubject> {
        if (expectedState == ExpectedMediaState.TRASHED && Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return emptyMap()
        return subjects.groupBy(OperationSubject::mediaType).flatMap { (type, typedSubjects) ->
            typedSubjects.chunked(QUERY_BATCH_SIZE).flatMap { chunk ->
                querySubjects(type, chunk.map(OperationSubject::id), includeTrashed = true)
            }
        }.filter { current ->
            when (expectedState) {
                ExpectedMediaState.ACTIVE -> !current.isTrashed
                ExpectedMediaState.TRASHED -> current.isTrashed
            }
        }.associateBy(OperationSubject::contentUri)
    }

    override suspend fun conflictingNames(
        destinationRelativePath: String,
        subjects: List<OperationSubject>,
        desiredNames: List<String>,
    ): Set<String> {
        val excluded = subjects.mapTo(hashSetOf(), OperationSubject::contentUri)
        return subjects.map(OperationSubject::mediaType).distinct().flatMap { type ->
            desiredNames.filter(String::isNotBlank).chunked(QUERY_BATCH_SIZE).flatMap { names ->
                queryNames(type, destinationRelativePath, names)
                    .filterNot { it.first in excluded }
                    .map { it.second }
            }
        }.toSet()
    }

    fun createConsentRequest(type: MediaOperationType, subjects: List<OperationSubject>): PendingIntent? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        val uris = subjects.map { Uri.parse(it.contentUri) }
        return when (type) {
            MediaOperationType.TRASH -> MediaStore.createTrashRequest(resolver, uris, true)
            MediaOperationType.RESTORE_FROM_TRASH -> MediaStore.createTrashRequest(resolver, uris, false)
            MediaOperationType.DELETE_PERMANENTLY -> MediaStore.createDeleteRequest(resolver, uris)
            MediaOperationType.RENAME, MediaOperationType.MOVE -> MediaStore.createWriteRequest(resolver, uris)
            MediaOperationType.COPY -> null
        }
    }

    fun executeWrite(operation: ValidatedMediaOperation, subjects: List<OperationSubject>): List<OperationItemResult> =
        subjects.map { subject ->
            try {
                val values = ContentValues().apply {
                    when (operation.type) {
                        MediaOperationType.RENAME -> put(MediaStore.MediaColumns.DISPLAY_NAME, operation.resolvedDisplayName)
                        MediaOperationType.MOVE -> put(MediaStore.MediaColumns.RELATIVE_PATH, operation.destinationRelativePath)
                        else -> error("Unsupported write operation ${operation.type}")
                    }
                }
                val updated = resolver.update(Uri.parse(subject.contentUri), values, null, null)
                if (updated != 1) {
                    failed(subject, OperationFailureCode.VERIFICATION_FAILED, "O Android não confirmou a alteração.")
                } else {
                    val current = querySubjects(subject.mediaType, listOf(subject.id), includeTrashed = true).singleOrNull()
                    val verified = when (operation.type) {
                        MediaOperationType.RENAME -> current?.displayName == operation.resolvedDisplayName
                        MediaOperationType.MOVE -> OperationValidator.normalizeRelativePath(current?.relativePath) == operation.destinationRelativePath
                        else -> false
                    }
                    if (verified && current != null) OperationItemResult(subject, true, current)
                    else failed(subject, OperationFailureCode.VERIFICATION_FAILED, "A alteração não pôde ser verificada no MediaStore.")
                }
            } catch (exception: SecurityException) {
                Log.w(TAG, "Media write permission rejected", exception)
                failed(subject, OperationFailureCode.PERMISSION_DENIED, "O Android não autorizou a alteração.")
            } catch (exception: RuntimeException) {
                Log.e(TAG, "Media write failed", exception)
                failed(subject, OperationFailureCode.IO_ERROR, "Falha técnica ao alterar a mídia.")
            }
        }

    fun executeCopies(operation: ValidatedMediaOperation, subjects: List<OperationSubject>): List<OperationItemResult> =
        subjects.map { copyOne(it, requireNotNull(operation.destinationRelativePath)) }

    fun verifyConsentOperation(type: MediaOperationType, subjects: List<OperationSubject>): List<OperationItemResult> =
        subjects.map { subject ->
            val current = querySubjects(subject.mediaType, listOf(subject.id), includeTrashed = true).singleOrNull()
            val succeeded = when (type) {
                MediaOperationType.TRASH -> current?.isTrashed == true
                MediaOperationType.RESTORE_FROM_TRASH -> current?.isTrashed == false
                MediaOperationType.DELETE_PERMANENTLY -> current == null
                else -> false
            }
            if (succeeded) OperationItemResult(subject, true, current ?: subject)
            else failed(subject, OperationFailureCode.VERIFICATION_FAILED, "O resultado não foi confirmado pelo MediaStore.")
        }

    fun availableExternalBytes(): Long? = runCatching {
        StatFs(Environment.getExternalStorageDirectory().absolutePath).availableBytes
    }.getOrNull()

    private fun copyOne(subject: OperationSubject, destination: String): OperationItemResult {
        val sourceUri = Uri.parse(subject.contentUri)
        val displayName = subject.displayName
            ?: return failed(subject, OperationFailureCode.INVALID_NAME, "A mídia não possui um nome válido.")
        val collection = collectionUri(subject.mediaType)
        var destinationUri: Uri? = null
        return try {
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
                subject.mimeType?.let { put(MediaStore.MediaColumns.MIME_TYPE, it) }
                put(MediaStore.MediaColumns.RELATIVE_PATH, destination)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val createdUri = resolver.insert(collection, values)
                ?: throw IOException("MediaStore did not create the destination")
            destinationUri = createdUri
            val copiedBytes = resolver.openInputStream(sourceUri).use { input ->
                requireNotNull(input) { "Unable to open source" }
                resolver.openOutputStream(createdUri, "w").use { output ->
                    requireNotNull(output) { "Unable to open destination" }
                    val buffer = ByteArray(COPY_BUFFER_BYTES)
                    var total = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        total += read
                    }
                    output.flush()
                    total
                }
            }
            if (subject.sizeBytes != null && copiedBytes != subject.sizeBytes) {
                throw IOException("Copied size differs from MediaStore size")
            }
            val published = resolver.update(
                createdUri,
                ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) },
                null,
                null,
            )
            if (published != 1) throw IOException("Unable to publish copied media")
            val id = ContentUris.parseId(createdUri)
            val current = querySubjects(subject.mediaType, listOf(id), includeTrashed = true).singleOrNull()
                ?: throw IOException("Copied media not visible in MediaStore")
            if (current.displayName != displayName || current.mimeType != subject.mimeType) {
                throw IOException("Copied metadata verification failed")
            }
            OperationItemResult(subject, true, current)
        } catch (exception: Exception) {
            Log.e(TAG, "Media copy failed; removing incomplete app-owned destination", exception)
            destinationUri?.let { incomplete ->
                runCatching { resolver.delete(incomplete, null, null) }
                    .onFailure { Log.e(TAG, "Unable to remove incomplete app-owned copy", it) }
            }
            failed(subject, OperationFailureCode.IO_ERROR, "Não foi possível concluir e verificar a cópia.")
        }
    }

    private fun querySubjects(type: MediaType, ids: List<Long>, includeTrashed: Boolean): List<OperationSubject> {
        if (ids.isEmpty()) return emptyList()
        val projection = buildList {
            add(MediaStore.MediaColumns._ID)
            add(MediaStore.MediaColumns.DISPLAY_NAME)
            add(MediaStore.MediaColumns.MIME_TYPE)
            add(MediaStore.MediaColumns.SIZE)
            add(MediaStore.MediaColumns.DATE_MODIFIED)
            add(MediaStore.MediaColumns.RELATIVE_PATH)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) add(MediaStore.MediaColumns.IS_TRASHED)
        }.toTypedArray()
        val selection = "${MediaStore.MediaColumns._ID} IN (${ids.joinToString { "?" }})"
        val cursor = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            resolver.query(
                collectionUri(type),
                projection,
                Bundle().apply {
                    putString(ContentResolver.QUERY_ARG_SQL_SELECTION, selection)
                    putStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, ids.map(Long::toString).toTypedArray())
                    if (includeTrashed) putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_INCLUDE)
                },
                null,
            )
        } else {
            resolver.query(collectionUri(type), projection, selection, ids.map(Long::toString).toTypedArray(), null)
        } ?: return emptyList()
        return cursor.use { mapSubjects(it, type) }
    }

    private fun queryNames(type: MediaType, path: String, names: List<String>): List<Pair<String, String>> {
        if (names.isEmpty()) return emptyList()
        val selection = "${MediaStore.MediaColumns.RELATIVE_PATH} = ? AND ${MediaStore.MediaColumns.DISPLAY_NAME} IN (${names.joinToString { "?" }})"
        val args = arrayOf(path) + names.toTypedArray()
        return resolver.query(
            collectionUri(type),
            arrayOf(MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME),
            selection,
            args,
            null,
        )?.use { cursor ->
            val idIndex = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
            val nameIndex = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
            buildList {
                while (cursor.moveToNext()) {
                    val uri = ContentUris.withAppendedId(collectionUri(type), cursor.getLong(idIndex)).toString()
                    add(uri to cursor.getString(nameIndex))
                }
            }
        }.orEmpty()
    }

    private fun mapSubjects(cursor: Cursor, type: MediaType): List<OperationSubject> {
        val id = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
        val name = cursor.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
        val mime = cursor.getColumnIndex(MediaStore.MediaColumns.MIME_TYPE)
        val size = cursor.getColumnIndex(MediaStore.MediaColumns.SIZE)
        val modified = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_MODIFIED)
        val path = cursor.getColumnIndex(MediaStore.MediaColumns.RELATIVE_PATH)
        val trashed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) cursor.getColumnIndex(MediaStore.MediaColumns.IS_TRASHED) else -1
        return buildList(cursor.count.coerceAtLeast(0)) {
            while (cursor.moveToNext()) {
                val mediaId = cursor.getLong(id)
                add(
                    OperationSubject(
                        id = mediaId,
                        contentUri = ContentUris.withAppendedId(collectionUri(type), mediaId).toString(),
                        mediaType = type,
                        displayName = cursor.stringOrNull(name),
                        mimeType = cursor.stringOrNull(mime),
                        sizeBytes = cursor.nonNegativeLongOrNull(size),
                        dateModifiedMillis = unixSecondsToMillisOrNull(cursor.longOrNull(modified)),
                        relativePath = cursor.stringOrNull(path),
                        isTrashed = trashed >= 0 && !cursor.isNull(trashed) && cursor.getInt(trashed) != 0,
                    ),
                )
            }
        }
    }

    private fun collectionUri(type: MediaType): Uri = when (type) {
        MediaType.IMAGE -> MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        MediaType.VIDEO -> MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
    }

    private fun failed(subject: OperationSubject, code: OperationFailureCode, message: String) =
        OperationItemResult(subject, false, failure = OperationFailure(subject, code, message))

    private companion object {
        const val TAG = "MediaOperations"
        const val QUERY_BATCH_SIZE = 400
        const val COPY_BUFFER_BYTES = 128 * 1024
    }
}

private fun Cursor.longOrNull(index: Int): Long? = if (index < 0 || isNull(index)) null else getLong(index)
private fun Cursor.nonNegativeLongOrNull(index: Int): Long? = longOrNull(index)?.takeIf { it >= 0L }
private fun Cursor.stringOrNull(index: Int): String? = if (index < 0 || isNull(index)) null else getString(index)
