package com.linz.smartgallery.data.mediastore

import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.database.ContentObserver
import android.database.Cursor
import android.net.Uri
import android.provider.MediaStore
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.linz.smartgallery.domain.model.MediaItem
import com.linz.smartgallery.domain.model.MediaType
import com.linz.smartgallery.domain.util.unixMillisOrNull
import com.linz.smartgallery.domain.util.unixSecondsToMillisOrNull
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

data class MediaStoreKey(val contentUri: String)

class MediaStoreDataSource(
    context: Context,
) {
    private val appContext = context.applicationContext
    private val contentResolver: ContentResolver = appContext.contentResolver

    fun queryImages(minGenerationExclusive: Long? = null): List<MediaItem> = queryCollection(
        collectionUri = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL),
        mediaType = MediaType.IMAGE,
        projection = projectionFor(MediaType.IMAGE),
        minGenerationExclusive = minGenerationExclusive,
    )

    fun queryVideos(minGenerationExclusive: Long? = null): List<MediaItem> = queryCollection(
        collectionUri = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL),
        mediaType = MediaType.VIDEO,
        projection = projectionFor(MediaType.VIDEO),
        minGenerationExclusive = minGenerationExclusive,
    )

    fun currentVersion(): String = MediaStore.getVersion(appContext, MediaStore.VOLUME_EXTERNAL)

    fun currentGeneration(): Long? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        MediaStore.getGeneration(appContext, MediaStore.VOLUME_EXTERNAL)
    } else {
        null
    }

    fun queryKeys(readImages: Boolean, readVideos: Boolean): Set<MediaStoreKey> = buildSet {
        if (readImages) addAll(queryCollectionKeys(MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)))
        if (readVideos) addAll(queryCollectionKeys(MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)))
    }

    fun observeChanges(): Flow<Unit> = callbackFlow {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                trySend(Unit)
            }
        }
        val imageUri = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        val videoUri = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        contentResolver.registerContentObserver(imageUri, true, observer)
        contentResolver.registerContentObserver(videoUri, true, observer)
        awaitClose { contentResolver.unregisterContentObserver(observer) }
    }

    private fun queryCollection(
        collectionUri: Uri,
        mediaType: MediaType,
        projection: Array<String>,
        minGenerationExclusive: Long?,
    ): List<MediaItem> {
        val cursor = try {
            query(collectionUri, projection, minGenerationExclusive)
        } catch (exception: IllegalArgumentException) {
            Log.w(TAG, "Optional MediaStore columns unavailable; using core projection", exception)
            query(collectionUri, coreProjection, null)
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

    private fun query(
        collectionUri: Uri,
        projection: Array<String>,
        minGenerationExclusive: Long?,
    ): Cursor? =
        contentResolver.query(
            collectionUri,
            projection,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && minGenerationExclusive != null) {
                "${MediaStore.MediaColumns.GENERATION_MODIFIED} > ?"
            } else {
                null
            },
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && minGenerationExclusive != null) {
                arrayOf(minGenerationExclusive.toString())
            } else {
                null
            },
            "${MediaStore.MediaColumns.DATE_ADDED} DESC",
        )

    private fun queryCollectionKeys(collectionUri: Uri): Set<MediaStoreKey> {
        val cursor = contentResolver.query(
            collectionUri,
            arrayOf(MediaStore.MediaColumns._ID),
            null,
            null,
            null,
        ) ?: error("MediaStore returned a null cursor while reading keys")
        return cursor.use {
            val idColumn = it.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
            buildSet(it.count.coerceAtLeast(0)) {
                while (it.moveToNext()) {
                    add(MediaStoreKey(ContentUris.withAppendedId(collectionUri, it.getLong(idColumn)).toString()))
                }
            }
        }
    }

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
