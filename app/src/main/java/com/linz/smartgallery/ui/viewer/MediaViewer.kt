package com.linz.smartgallery.ui.viewer

import android.util.Log
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem as PlayerMediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil3.compose.AsyncImage
import com.linz.smartgallery.domain.model.MediaItem
import com.linz.smartgallery.domain.model.MediaType
import com.linz.smartgallery.domain.util.formatBytes
import com.linz.smartgallery.domain.util.formatDuration
import com.linz.smartgallery.operations.MediaOperationType
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MediaViewer(
    items: List<MediaItem>,
    initialIndex: Int,
    requestedAtNanos: Long,
    onClose: () -> Unit,
    onOperation: (MediaOperationType, MediaItem) -> Unit,
) {
    BackHandler(onBack = onClose)
    val pagerState = rememberPagerState(initialPage = initialIndex.coerceIn(items.indices)) { items.size }
    var detailsVisible by remember { mutableStateOf(false) }
    var menuExpanded by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        Log.i(TAG, "Media viewer opened: index=$initialIndex, compose=${elapsed(requestedAtNanos)} ms")
    }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        HorizontalPager(
            state = pagerState,
            beyondViewportPageCount = 1,
            modifier = Modifier.fillMaxSize(),
            key = { page -> "${items[page].mediaType}:${items[page].id}" },
        ) { page ->
            val item = items[page]
            if (item.mediaType == MediaType.IMAGE) {
                ZoomableImage(item, requestedAtNanos, page == pagerState.currentPage)
            } else if (page == pagerState.currentPage) {
                VideoPlayer(item, requestedAtNanos)
            } else {
                Box(Modifier.fillMaxSize().background(Color.Black))
            }
        }
        TopAppBar(
            title = { Text(items[pagerState.currentPage].displayName ?: "Mídia", maxLines = 1) },
            navigationIcon = { TextButton(onClick = onClose) { Text("←") } },
            actions = {
                TextButton(onClick = { menuExpanded = true }) { Text("⋮", style = MaterialTheme.typography.headlineSmall) }
                DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                    DropdownMenuItem(
                        text = { Text("Detalhes") },
                        onClick = { menuExpanded = false; detailsVisible = !detailsVisible },
                    )
                    listOf(
                        MediaOperationType.RENAME to "Renomear",
                        MediaOperationType.MOVE to "Mover",
                        MediaOperationType.COPY to "Copiar",
                        MediaOperationType.TRASH to "Lixeira",
                        MediaOperationType.DELETE_PERMANENTLY to "Excluir permanentemente",
                    ).forEach { (type, label) ->
                        DropdownMenuItem(
                            text = { Text(label) },
                            onClick = {
                                menuExpanded = false
                                onOperation(type, items[pagerState.currentPage])
                            },
                        )
                    }
                }
            },
        )
        if (detailsVisible) {
            MediaDetails(
                item = items[pagerState.currentPage],
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }
}

@Composable
private fun ZoomableImage(item: MediaItem, requestedAtNanos: Long, isCurrentPage: Boolean) {
    var scale by remember(item.uri) { mutableFloatStateOf(1f) }
    var offset by remember(item.uri) { mutableStateOf(Offset.Zero) }
    val transformState = rememberTransformableState { _, zoomChange, panChange, _ ->
        scale = (scale * zoomChange).coerceIn(1f, 5f)
        offset = if (scale == 1f) Offset.Zero else offset + panChange
    }
    AsyncImage(
        model = item.uri,
        contentDescription = item.displayName,
        contentScale = ContentScale.Fit,
        onSuccess = { if (isCurrentPage) Log.i(TAG, "Viewer image ready: ${elapsed(requestedAtNanos)} ms") },
        onError = { Log.w(TAG, "Viewer image failed") },
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer(scaleX = scale, scaleY = scale, translationX = offset.x, translationY = offset.y)
            .pointerInput(item.uri) {
                detectTapGestures(onDoubleTap = {
                    scale = if (scale > 1f) 1f else 2.5f
                    if (scale == 1f) offset = Offset.Zero
                })
            }
            .transformable(state = transformState, canPan = { scale > 1f }),
    )
}

@Composable
private fun VideoPlayer(item: MediaItem, requestedAtNanos: Long) {
    val context = LocalContext.current
    val player = remember(item.uri) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(PlayerMediaItem.fromUri(item.uri))
            prepare()
            playWhenReady = false
        }
    }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onRenderedFirstFrame() {
                Log.i(TAG, "Viewer video first frame: ${elapsed(requestedAtNanos)} ms")
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                Log.i(TAG, "Viewer video playing=$isPlaying")
            }

            override fun onPositionDiscontinuity(
                oldPosition: Player.PositionInfo,
                newPosition: Player.PositionInfo,
                reason: Int,
            ) {
                Log.i(TAG, "Viewer video seek: position=${newPosition.positionMs} ms, reason=$reason")
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener); player.release() }
    }
    AndroidView(
        factory = {
            PlayerView(it).apply {
                this.player = player
                useController = true
                layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            }
        },
        update = { it.player = player },
        modifier = Modifier.fillMaxSize(),
    )
}

@Composable
private fun MediaDetails(item: MediaItem, modifier: Modifier = Modifier) {
    Card(modifier.fillMaxWidth().padding(12.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(item.displayName ?: "Sem nome", style = MaterialTheme.typography.titleMedium)
            Text("Tamanho: ${item.sizeBytes?.let(::formatBytes) ?: "desconhecido"}")
            Text("Resolução: ${if (item.width != null && item.height != null) "${item.width} × ${item.height}" else "desconhecida"}")
            Text("Data: ${item.dateTakenMillis?.let { DateFormat.getDateTimeInstance().format(Date(it)) } ?: "desconhecida"}")
            Text("Pasta: ${item.relativePath ?: item.bucketName ?: "desconhecida"}")
            Text("Tipo: ${item.mimeType ?: item.mediaType.name}")
            item.durationMs?.let { Text("Duração: ${formatDuration(it)}") }
        }
    }
}

private fun elapsed(startedAt: Long): Long = (System.nanoTime() - startedAt) / 1_000_000L
private const val TAG = "MediaViewer"
