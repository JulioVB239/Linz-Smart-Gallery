package com.linz.smartgallery.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.linz.smartgallery.R
import com.linz.smartgallery.domain.model.MediaItem
import com.linz.smartgallery.domain.model.MediaLibrarySnapshot
import com.linz.smartgallery.domain.model.MediaType
import com.linz.smartgallery.domain.util.formatBytes
import com.linz.smartgallery.domain.util.formatDuration
import com.linz.smartgallery.media.permission.MediaAccessLevel
import com.linz.smartgallery.media.permission.MediaPermissionStatus
import com.linz.smartgallery.media.thumbnail.ThumbnailLoader
import com.linz.smartgallery.ui.gallery.GalleryBenchmarkTracker
import com.linz.smartgallery.ui.library.MediaLibraryUiState
import com.linz.smartgallery.ui.library.MediaLibraryViewModel
import kotlinx.coroutines.flow.first
import java.text.NumberFormat

@Composable
fun LinzSmartGalleryApp(
    viewModel: MediaLibraryViewModel,
    thumbnailLoader: ThumbnailLoader,
    benchmarkTracker: GalleryBenchmarkTracker,
    onRequestPermissions: () -> Unit,
    onOpenAppSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    MediaLibraryScreen(
        uiState = uiState,
        thumbnailLoader = thumbnailLoader,
        benchmarkTracker = benchmarkTracker,
        onRequestPermissions = onRequestPermissions,
        onOpenAppSettings = onOpenAppSettings,
        onRefresh = viewModel::refreshLibrary,
        modifier = modifier,
    )
}

@Composable
private fun MediaLibraryScreen(
    uiState: MediaLibraryUiState,
    thumbnailLoader: ThumbnailLoader,
    benchmarkTracker: GalleryBenchmarkTracker,
    onRequestPermissions: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(modifier = modifier) { innerPadding ->
        when (uiState) {
            is MediaLibraryUiState.Success -> GalleryGrid(
                permissionStatus = uiState.permissionStatus,
                snapshot = uiState.snapshot,
                thumbnailLoader = thumbnailLoader,
                benchmarkTracker = benchmarkTracker,
                onRefresh = onRefresh,
                onManagePartialAccess = onRequestPermissions,
                isSyncing = uiState.isSyncing,
                modifier = Modifier.padding(innerPadding),
            )

            is MediaLibraryUiState.Empty -> StateColumn(Modifier.padding(innerPadding)) {
                AppTitle()
                LibrarySummary(uiState.permissionStatus, uiState.snapshot)
                Spacer(Modifier.height(20.dp))
                Text(
                    text = stringResource(R.string.empty_library),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(20.dp))
                Button(onClick = onRefresh) { Text(stringResource(R.string.refresh_library)) }
                if (uiState.isSyncing) {
                    Spacer(Modifier.height(8.dp))
                    Text(stringResource(R.string.syncing_library))
                }
            }

            MediaLibraryUiState.PermissionRequired -> StateColumn(Modifier.padding(innerPadding)) {
                PermissionContent(false, false, onRequestPermissions, onOpenAppSettings)
            }

            is MediaLibraryUiState.PermissionDenied -> StateColumn(Modifier.padding(innerPadding)) {
                PermissionContent(
                    true,
                    uiState.openSettingsSuggested,
                    onRequestPermissions,
                    onOpenAppSettings,
                )
            }

            MediaLibraryUiState.Unknown,
            MediaLibraryUiState.RequestingPermission,
            is MediaLibraryUiState.Loading,
            -> StateColumn(Modifier.padding(innerPadding)) {
                AppTitle()
                CircularProgressIndicator()
                Spacer(Modifier.height(16.dp))
                Text(
                    if (uiState is MediaLibraryUiState.Loading) {
                        stringResource(R.string.analyzing_library)
                    } else {
                        stringResource(R.string.checking_access)
                    },
                )
            }

            is MediaLibraryUiState.Error -> StateColumn(Modifier.padding(innerPadding)) {
                AppTitle()
                Text(stringResource(R.string.error_title), style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(8.dp))
                Text(uiState.message, textAlign = TextAlign.Center)
                Spacer(Modifier.height(20.dp))
                Button(onClick = onRefresh) { Text(stringResource(R.string.try_again)) }
            }
        }
    }
}

@Composable
private fun GalleryGrid(
    permissionStatus: MediaPermissionStatus,
    snapshot: MediaLibrarySnapshot,
    thumbnailLoader: ThumbnailLoader,
    benchmarkTracker: GalleryBenchmarkTracker,
    onRefresh: () -> Unit,
    onManagePartialAccess: () -> Unit,
    isSyncing: Boolean,
    modifier: Modifier = Modifier,
) {
    val gridState = rememberLazyGridState()
    LaunchedEffect(snapshot.items) {
        benchmarkTracker.onFirstData(snapshot.items.size)
    }
    LaunchedEffect(gridState, snapshot.items) {
        snapshotFlow {
            gridState.layoutInfo.visibleItemsInfo
                .mapNotNull { it.key as? String }
                .filter { it.startsWith(MEDIA_KEY_PREFIX) }
                .toSet()
        }.first { it.isNotEmpty() }.also(benchmarkTracker::onInitialViewport)
    }

    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 104.dp),
        state = gridState,
        modifier = modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(4.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        item(key = "header", span = { GridItemSpan(maxLineSpan) }) {
            GalleryHeader(
                permissionStatus = permissionStatus,
                snapshot = snapshot,
                onRefresh = onRefresh,
                onManagePartialAccess = onManagePartialAccess,
                isSyncing = isSyncing,
            )
        }
        items(
            items = snapshot.items,
            key = { mediaKey(it) },
            contentType = { it.mediaType },
        ) { item ->
            MediaCell(
                item = item,
                thumbnailLoader = thumbnailLoader,
                onThumbnailLoaded = {
                    benchmarkTracker.onThumbnailLoaded(mediaKey(item))
                },
                onThumbnailFailed = {
                    benchmarkTracker.onThumbnailFailed(mediaKey(item))
                },
            )
        }
    }
}

@Composable
private fun GalleryHeader(
    permissionStatus: MediaPermissionStatus,
    snapshot: MediaLibrarySnapshot,
    onRefresh: () -> Unit,
    onManagePartialAccess: () -> Unit,
    isSyncing: Boolean,
) {
    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp)) {
        AppTitle()
        Text(
            text = stringResource(R.string.media_count, formatCount(snapshot.stats.totalCount)),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
        )
        if (isSyncing) {
            Text(
                text = stringResource(R.string.syncing_library),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "${formatCount(snapshot.stats.imageCount)} ${stringResource(R.string.images).lowercase()} · ${formatBytes(snapshot.stats.imageSizeBytes)}",
                style = MaterialTheme.typography.bodySmall,
            )
            Text(
                text = "${formatCount(snapshot.stats.videoCount)} ${stringResource(R.string.videos).lowercase()} · ${formatBytes(snapshot.stats.videoSizeBytes)}",
                style = MaterialTheme.typography.bodySmall,
            )
        }
        Text(
            text = stringResource(
                R.string.access_summary,
                accessLabel(permissionStatus),
                snapshot.scanDurationMillis,
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onRefresh) { Text(stringResource(R.string.refresh_library)) }
            if (permissionStatus.level == MediaAccessLevel.PARTIAL) {
                OutlinedButton(onClick = onManagePartialAccess) {
                    Text(stringResource(R.string.manage_available_media))
                }
            }
        }
    }
}

@Composable
private fun MediaCell(
    item: MediaItem,
    thumbnailLoader: ThumbnailLoader,
    onThumbnailLoaded: () -> Unit,
    onThumbnailFailed: () -> Unit,
) {
    var requestedSizePx by remember { mutableIntStateOf(0) }
    val durationLabel = remember(item.durationMs) {
        item.durationMs?.takeIf { it > 0L }?.let(::formatDuration)
    }
    Box(
        modifier = Modifier
            .aspectRatio(1f)
            .onSizeChanged { requestedSizePx = minOf(it.width, it.height) }
            .clip(MaterialTheme.shapes.extraSmall),
    ) {
        if (requestedSizePx > 0) {
            thumbnailLoader.Thumbnail(
                item = item,
                requestedSizePx = requestedSizePx,
                contentDescription = item.displayName,
                onSuccess = onThumbnailLoaded,
                onError = onThumbnailFailed,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            )
        }
        if (item.mediaType == MediaType.VIDEO) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(5.dp)
                    .background(Color.Black.copy(alpha = 0.68f), MaterialTheme.shapes.extraSmall)
                    .padding(horizontal = 5.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text("▶", color = Color.White, style = MaterialTheme.typography.labelSmall)
                durationLabel?.let {
                    Text(
                        text = it,
                        color = Color.White,
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            }
        }
    }
}

@Composable
private fun LibrarySummary(
    permissionStatus: MediaPermissionStatus,
    snapshot: MediaLibrarySnapshot,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text(stringResource(R.string.media_count, formatCount(snapshot.stats.totalCount)))
            Text(formatBytes(snapshot.stats.totalSizeBytes))
            Text(accessLabel(permissionStatus), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun PermissionContent(
    denied: Boolean,
    openSettingsSuggested: Boolean,
    onRequestPermissions: () -> Unit,
    onOpenAppSettings: () -> Unit,
) {
    AppTitle()
    Text(
        text = stringResource(if (denied) R.string.access_denied_title else R.string.permission_title),
        style = MaterialTheme.typography.titleLarge,
        textAlign = TextAlign.Center,
    )
    Spacer(Modifier.height(12.dp))
    Text(
        text = stringResource(
            if (denied) R.string.access_denied_description else R.string.permission_description,
        ),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
    )
    Spacer(Modifier.height(24.dp))
    if (openSettingsSuggested) {
        Button(onClick = onOpenAppSettings) { Text(stringResource(R.string.open_app_settings)) }
    } else {
        Button(onClick = onRequestPermissions) {
            Text(
                stringResource(
                    if (denied) R.string.try_permission_again else R.string.allow_library_access,
                ),
            )
        }
    }
}

@Composable
private fun AppTitle() {
    Text(
        text = stringResource(R.string.app_name),
        style = MaterialTheme.typography.headlineMedium,
        modifier = Modifier.fillMaxWidth(),
    )
    Text(
        text = stringResource(R.string.technical_preview),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.labelLarge,
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(16.dp))
}

@Composable
private fun StateColumn(
    modifier: Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        content = content,
    )
}

@Composable
private fun accessLabel(permissionStatus: MediaPermissionStatus): String =
    when (permissionStatus.level) {
        MediaAccessLevel.FULL -> stringResource(R.string.access_full)
        MediaAccessLevel.PARTIAL -> stringResource(R.string.access_partial)
        MediaAccessLevel.DENIED -> stringResource(R.string.access_denied)
    }

private fun formatCount(count: Long): String = NumberFormat.getIntegerInstance().format(count)

private fun mediaKey(item: MediaItem): String = "$MEDIA_KEY_PREFIX${item.mediaType}:${item.id}"

private const val MEDIA_KEY_PREFIX = "media:"
