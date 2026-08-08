package com.linz.smartgallery.media.thumbnail

import android.content.Context
import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import coil3.ImageLoader
import coil3.bitmapFactoryMaxParallelism
import coil3.compose.AsyncImage
import coil3.disk.DiskCache
import coil3.memory.MemoryCache
import coil3.request.ImageRequest
import coil3.request.allowRgb565
import coil3.video.VideoFrameDecoder
import com.linz.smartgallery.domain.model.MediaItem
import com.linz.smartgallery.domain.model.MediaType
import okio.Path.Companion.toPath

interface ThumbnailLoader {
    @Composable
    fun Thumbnail(
        item: MediaItem,
        requestedSizePx: Int,
        contentDescription: String?,
        onSuccess: () -> Unit,
        onError: () -> Unit,
        modifier: Modifier = Modifier,
    )
}

class CoilThumbnailLoader(context: Context) : ThumbnailLoader {
    private val appContext = context.applicationContext
    private val imageLoader = ImageLoader.Builder(appContext)
        .bitmapFactoryMaxParallelism(2)
        .memoryCache {
            MemoryCache.Builder()
                .maxSizePercent(appContext, 0.10)
                .build()
        }
        .diskCache {
            DiskCache.Builder()
                .directory(appContext.cacheDir.resolve("thumbnail_cache").absolutePath.toPath())
                .maxSizePercent(0.02)
                .build()
        }
        .components {
            add(VideoFrameDecoder.Factory())
        }
        .build()

    @Composable
    override fun Thumbnail(
        item: MediaItem,
        requestedSizePx: Int,
        contentDescription: String?,
        onSuccess: () -> Unit,
        onError: () -> Unit,
        modifier: Modifier,
    ) {
        val currentOnSuccess by rememberUpdatedState(onSuccess)
        val currentOnError by rememberUpdatedState(onError)
        var failed by remember(item.mediaType, item.id) { mutableStateOf(false) }
        val request = remember(item.mediaType, item.id, item.uri) {
            ImageRequest.Builder(appContext)
                .data(item.uri)
                .allowRgb565(true)
                .apply {
                    if (item.mediaType == MediaType.VIDEO) {
                        decoderFactory { result, options, _ ->
                            VideoFrameDecoder(result.source, options)
                        }
                    }
                }
                .build()
        }

        Box(
            modifier = modifier.background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            AsyncImage(
                model = request,
                imageLoader = imageLoader,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                onLoading = { failed = false },
                onSuccess = {
                    failed = false
                    currentOnSuccess()
                },
                onError = { result ->
                    failed = true
                    currentOnError()
                    Log.w(
                        TAG,
                        "Thumbnail failed for ${item.mediaType}, id=${item.id}",
                        result.result.throwable,
                    )
                },
            )
            if (failed) {
                Text(
                    text = "!",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.titleLarge,
                )
            }
        }
    }

    private companion object {
        const val TAG = "CoilThumbnailLoader"
    }
}
