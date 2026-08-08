package com.linz.smartgallery.data.mediastore

import android.content.ContentResolver
import android.content.ContentUris
import android.database.Cursor
import android.net.Uri
import android.provider.MediaStore
import android.os.Build
import android.util.Log
import com.linz.smartgallery.domain.model.MediaItem
import com.linz.smartgallery.domain.model.MediaType
import com.linz.smartgallery.domain.util.unixMillisOrNull
import com.linz.smartgallery.domain.util.unixSecondsToMillisOrNull

class MediaStoreDataSource(
    private val contentResolver: ContentResolver,
) {
    fun queryImages(): List<MediaItem> = queryCollection(
        collectionUri = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL),
        mediaType = MediaType.IMAGE,
        projection = projectionFor(MediaType.IMAGE),
    )

    fun queryVideos(): List<MediaItem> = queryCollection(
        collectionUri = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL),
        mediaType = MediaType.VIDEO,
        projection = projectionFor(MediaType.VIDEO),
    )

    private fun queryCollection(
        collectionUri: Uri,
        mediaType: MediaType,
        projection: Array<String>,
    ): List<MediaItem> {
        val cursor = try {
            query(collectionUri, projection)
        } catch (exception: IllegalArgumentException) {
            Log.w(TAG, "Optional MediaStore columns unavailable; using core projection", exception)
            query(collectionUri, coreProjection)
        } ?: error("MediaStore returned a null cursor for $mediaType")

        return cursor.use { mediaCursor ->
            val columns = MediaColumnIndices(mediaCursor)
            buildList(mediaCursor.count.coerceAtLeast(0)) {
                while (mediaCursor.moveToNext()) {
                    try {
                        mapCurrentRow(mediaCursor, columns, collectionUri, mediaType)?.let(::add)
                    } catch (exception: SecurityException) {
                        throw exception
                    } catch (exception: RuntimeException) {
                        Log.w(TAG, "Skipping one malformed MediaStore row", exception)
                    }
                }
            }
        }
    }

    private fun query(collectionUri: Uri, projection: Array<String>): Cursor? =
        contentResolver.query(
            collectionUri,
            projection,
            null,
            null,
            "${MediaStore.MediaColumns.DATE_ADDED} DESC",
        )

    private fun mapCurrentRow(
        cursor: Cursor,
        columns: MediaColumnIndices,
        collectionUri: Uri,
        mediaType: MediaType,
    ): MediaItem? {
        val id = cursor.longOrNull(columns.id) ?: return null
        return MediaItem(
            id = id,
            uri = ContentUris.withAppendedId(collectionUri, id),
            displayName = cursor.stringOrNull(columns.displayName),
            mimeType = cursor.stringOrNull(columns.mimeType),
            mediaType = mediaType,
            sizeBytes = cursor.nonNegativeLongOrNull(columns.size),
            dateAddedMillis = unixSecondsToMillisOrNull(cursor.longOrNull(columns.dateAdded)),
            dateModifiedMillis = unixSecondsToMillisOrNull(cursor.longOrNull(columns.dateModified)),
            dateTakenMillis = unixMillisOrNull(cursor.longOrNull(columns.dateTaken)),
            width = cursor.positiveIntOrNull(columns.width),
            height = cursor.positiveIntOrNull(columns.height),
            durationMs = if (mediaType == MediaType.VIDEO) {
                cursor.nonNegativeLongOrNull(columns.duration)
            } else {
                null
            },
            relativePath = cursor.stringOrNull(columns.relativePath),
            bucketId = cursor.stringOrNull(columns.bucketId),
            bucketName = cursor.stringOrNull(columns.bucketName),
            generationAdded = cursor.nonNegativeLongOrNull(columns.generationAdded),
            generationModified = cursor.nonNegativeLongOrNull(columns.generationModified),
        )
    }

    private class MediaColumnIndices(cursor: Cursor) {
        val id = cursor.getColumnIndex(MediaStore.MediaColumns._ID)
        val displayName = cursor.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
        val mimeType = cursor.getColumnIndex(MediaStore.MediaColumns.MIME_TYPE)
        val size = cursor.getColumnIndex(MediaStore.MediaColumns.SIZE)
        val dateAdded = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_ADDED)
        val dateModified = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_MODIFIED)
        val dateTaken = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_TAKEN)
        val width = cursor.getColumnIndex(MediaStore.MediaColumns.WIDTH)
        val height = cursor.getColumnIndex(MediaStore.MediaColumns.HEIGHT)
        val duration = cursor.getColumnIndex(MediaStore.MediaColumns.DURATION)
        val relativePath = cursor.getColumnIndex(MediaStore.MediaColumns.RELATIVE_PATH)
        val bucketId = cursor.getColumnIndex(MediaStore.Images.ImageColumns.BUCKET_ID)
        val bucketName = cursor.getColumnIndex(MediaStore.Images.ImageColumns.BUCKET_DISPLAY_NAME)
        val generationAdded = cursor.getColumnIndex(MediaStore.MediaColumns.GENERATION_ADDED)
        val generationModified = cursor.getColumnIndex(MediaStore.MediaColumns.GENERATION_MODIFIED)
    }

    private companion object {
        const val TAG = "MediaStoreDataSource"

        val coreProjection = arrayOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.MIME_TYPE,
            MediaStore.MediaColumns.SIZE,
            MediaStore.MediaColumns.DATE_ADDED,
            MediaStore.MediaColumns.DATE_MODIFIED,
        )

        val commonProjection = coreProjection + arrayOf(
            MediaStore.MediaColumns.DATE_TAKEN,
            MediaStore.MediaColumns.WIDTH,
            MediaStore.MediaColumns.HEIGHT,
            MediaStore.MediaColumns.RELATIVE_PATH,
            MediaStore.Images.ImageColumns.BUCKET_ID,
            MediaStore.Images.ImageColumns.BUCKET_DISPLAY_NAME,
        )

        fun projectionFor(mediaType: MediaType): Array<String> = commonProjection +
            (if (mediaType == MediaType.VIDEO) arrayOf(MediaStore.MediaColumns.DURATION) else emptyArray()) +
            (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                arrayOf(
                    MediaStore.MediaColumns.GENERATION_ADDED,
                    MediaStore.MediaColumns.GENERATION_MODIFIED,
                )
            } else {
                emptyArray()
            })
    }
}

private fun Cursor.longOrNull(index: Int): Long? =
    if (index < 0 || isNull(index)) null else getLong(index)

private fun Cursor.nonNegativeLongOrNull(index: Int): Long? =
    longOrNull(index)?.takeIf { it >= 0L }

private fun Cursor.positiveIntOrNull(index: Int): Int? =
    longOrNull(index)?.takeIf { it in 1..Int.MAX_VALUE }?.toInt()

private fun Cursor.stringOrNull(index: Int): String? =
    if (index < 0 || isNull(index)) null else getString(index)
