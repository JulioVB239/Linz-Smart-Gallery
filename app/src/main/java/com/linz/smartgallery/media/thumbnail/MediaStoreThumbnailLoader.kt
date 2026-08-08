package com.linz.smartgallery.media.thumbnail

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.os.CancellationSignal
import android.util.Log
import android.util.LruCache
import android.util.Size
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import com.linz.smartgallery.domain.model.MediaItem
import com.linz.smartgallery.domain.model.MediaType
import java.util.concurrent.Executors
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.CancellationException

class MediaStoreThumbnailLoader(context: Context) : ThumbnailLoader {
    private val contentResolver: ContentResolver = context.applicationContext.contentResolver
    private val executor = Executors.newFixedThreadPool(2) { runnable ->
        Thread(runnable, "MediaStoreThumbnail").apply { isDaemon = true }
    }
    private val memoryCache = object : LruCache<String, Bitmap>(memoryCacheBytes()) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.allocationByteCount
    }

    @Composable
    override fun Thumbnail(
        item: MediaItem,
        requestedSizePx: Int,
        contentDescription: String?,
        onSuccess: () -> Unit,
        onError: () -> Unit,
        modifier: Modifier,
    ) {
        val thumbnailSizePx = remember(requestedSizePx) {
            (requestedSizePx * 3 / 4).coerceAtLeast(128)
        }
        val cacheKey = remember(item.mediaType, item.id, thumbnailSizePx) {
            "${item.mediaType}:${item.id}:$thumbnailSizePx"
        }
        val currentOnSuccess by rememberUpdatedState(onSuccess)
        val currentOnError by rememberUpdatedState(onError)
        var state by remember(cacheKey) {
            mutableStateOf<ThumbnailState>(
                memoryCache.get(cacheKey)?.let(ThumbnailState::Success) ?: ThumbnailState.Loading,
            )
        }

        LaunchedEffect(cacheKey) {
            val cached = memoryCache.get(cacheKey)
            if (cached != null) {
                state = ThumbnailState.Success(cached)
                currentOnSuccess()
                return@LaunchedEffect
            }
            state = try {
                val bitmap = loadThumbnail(item, thumbnailSizePx)
                memoryCache.put(cacheKey, bitmap)
                currentOnSuccess()
                ThumbnailState.Success(bitmap)
            } catch (exception: Exception) {
                if (exception is CancellationException) throw exception
                currentOnError()
                Log.w(
                    TAG,
                    "Thumbnail failed for ${item.mediaType}, id=${item.id}",
                    exception,
                )
                ThumbnailState.Error
            }
        }

        Box(
            modifier = modifier.background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            when (val current = state) {
                ThumbnailState.Loading -> Unit
                ThumbnailState.Error -> Text(
                    text = "!",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.titleLarge,
                )

                is ThumbnailState.Success -> Image(
                    bitmap = current.bitmap.asImageBitmap(),
                    contentDescription = contentDescription,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }

    private suspend fun loadThumbnail(item: MediaItem, sizePx: Int): Bitmap =
        suspendCancellableCoroutine { continuation ->
            val cancellationSignal = CancellationSignal()
            continuation.invokeOnCancellation { cancellationSignal.cancel() }
            executor.execute {
                try {
                    val bitmap = contentResolver.loadThumbnail(
                        item.uri,
                        Size(sizePx, sizePx),
                        cancellationSignal,
                    )
                    val optimizedBitmap = optimizeBitmap(item, bitmap)
                    if (continuation.isActive) {
                        continuation.resume(optimizedBitmap)
                    } else {
                        optimizedBitmap.recycle()
                    }
                } catch (exception: Exception) {
                    if (continuation.isActive) continuation.resumeWithException(exception)
                }
            }
        }

    private fun optimizeBitmap(item: MediaItem, bitmap: Bitmap): Bitmap {
        val mimeType = item.mimeType.orEmpty().lowercase()
        val mayHaveAlpha = item.mediaType == MediaType.IMAGE &&
            (mimeType.contains("png") || mimeType.contains("webp"))
        if (mayHaveAlpha || bitmap.config == Bitmap.Config.RGB_565) return bitmap

        val compactBitmap = bitmap.copy(Bitmap.Config.RGB_565, false) ?: return bitmap
        bitmap.recycle()
        return compactBitmap
    }

    private sealed interface ThumbnailState {
        data object Loading : ThumbnailState
        data object Error : ThumbnailState
        data class Success(val bitmap: Bitmap) : ThumbnailState
    }

    private companion object {
        const val TAG = "MediaStoreThumbLoader"

        fun memoryCacheBytes(): Int =
            (Runtime.getRuntime().maxMemory() / 32L).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
    }
}
