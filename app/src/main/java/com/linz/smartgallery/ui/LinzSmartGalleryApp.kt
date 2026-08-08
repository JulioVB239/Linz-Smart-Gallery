package com.linz.smartgallery.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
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
import com.linz.smartgallery.domain.gallery.GroupingMode
import com.linz.smartgallery.domain.gallery.MediaGroup
import com.linz.smartgallery.domain.gallery.OrganizedGallery
import com.linz.smartgallery.domain.gallery.SortingMode
import com.linz.smartgallery.domain.util.formatBytes
import com.linz.smartgallery.domain.util.formatDuration
import com.linz.smartgallery.domain.selection.calculateSelectionSummary
import com.linz.smartgallery.media.permission.MediaAccessLevel
import com.linz.smartgallery.media.permission.MediaPermissionStatus
import com.linz.smartgallery.media.thumbnail.ThumbnailLoader
import com.linz.smartgallery.ui.gallery.GalleryBenchmarkTracker
import com.linz.smartgallery.ui.library.MediaLibraryUiState
import com.linz.smartgallery.ui.library.MediaLibraryViewModel
import com.linz.smartgallery.ui.viewer.MediaViewer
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
    val gridState = rememberLazyGridState()
    var viewerIndex by rememberSaveable { mutableIntStateOf(-1) }
    var viewerRequestedAt by remember { mutableLongStateOf(0L) }
    var selectedKeys by remember { mutableStateOf<Set<String>>(emptySet()) }
    val success = uiState as? MediaLibraryUiState.Success
    LaunchedEffect(success?.organization?.orderedItems) {
        val availableKeys = success?.organization?.orderedItems
            ?.mapTo(HashSet(), ::mediaKey)
            .orEmpty()
        selectedKeys = selectedKeys.intersect(availableKeys)
    }
    if (success != null && viewerIndex in success.organization.orderedItems.indices) {
        MediaViewer(
            items = success.organization.orderedItems,
            initialIndex = viewerIndex,
            requestedAtNanos = viewerRequestedAt,
            onClose = { viewerIndex = -1 },
        )
        return
    }
    MediaLibraryScreen(
        uiState = uiState,
        thumbnailLoader = thumbnailLoader,
        benchmarkTracker = benchmarkTracker,
        onRequestPermissions = onRequestPermissions,
        onOpenAppSettings = onOpenAppSettings,
        onRefresh = viewModel::refreshLibrary,
        onGroupingChanged = viewModel::setGroupingMode,
        onSortingChanged = viewModel::setSortingMode,
        gridState = gridState,
        onOpenMedia = { item ->
            viewerRequestedAt = System.nanoTime()
            viewerIndex = (uiState as? MediaLibraryUiState.Success)
                ?.organization?.orderedItems?.indexOfFirst { it.mediaType == item.mediaType && it.id == item.id }
                ?: -1
        },
        selectedKeys = selectedKeys,
        onToggleSelection = { item ->
            val startedAt = System.nanoTime()
            val key = mediaKey(item)
            selectedKeys = if (key in selectedKeys) selectedKeys - key else selectedKeys + key
            android.util.Log.i(SELECTION_TAG, "Selection updated: count=${selectedKeys.size}, model=${elapsedMillis(startedAt)} ms")
        },
        onSelectAll = {
            val startedAt = System.nanoTime()
            selectedKeys = (uiState as? MediaLibraryUiState.Success)
                ?.organization?.orderedItems?.mapTo(LinkedHashSet(), ::mediaKey).orEmpty()
            android.util.Log.i(SELECTION_TAG, "All media selected: count=${selectedKeys.size}, model=${elapsedMillis(startedAt)} ms")
        },
        onSelectGroup = { group ->
            val startedAt = System.nanoTime()
            selectedKeys = selectedKeys + group.items.map(::mediaKey)
            android.util.Log.i(SELECTION_TAG, "Group selected: count=${group.items.size}, total=${selectedKeys.size}, model=${elapsedMillis(startedAt)} ms")
        },
        onClearSelection = { selectedKeys = emptySet() },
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
    onGroupingChanged: (GroupingMode) -> Unit,
    onSortingChanged: (SortingMode) -> Unit,
    gridState: androidx.compose.foundation.lazy.grid.LazyGridState,
    onOpenMedia: (MediaItem) -> Unit,
    selectedKeys: Set<String>,
    onToggleSelection: (MediaItem) -> Unit,
    onSelectAll: () -> Unit,
    onSelectGroup: (MediaGroup) -> Unit,
    onClearSelection: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(modifier = modifier) { innerPadding ->
        when (uiState) {
            is MediaLibraryUiState.Success -> GalleryGrid(
                permissionStatus = uiState.permissionStatus,
                snapshot = uiState.snapshot,
                organization = uiState.organization,
                thumbnailLoader = thumbnailLoader,
                benchmarkTracker = benchmarkTracker,
                onRefresh = onRefresh,
                onManagePartialAccess = onRequestPermissions,
                isSyncing = uiState.isSyncing,
                onGroupingChanged = onGroupingChanged,
                onSortingChanged = onSortingChanged,
                gridState = gridState,
                onOpenMedia = onOpenMedia,
                selectedKeys = selectedKeys,
                onToggleSelection = onToggleSelection,
                onSelectAll = onSelectAll,
                onSelectGroup = onSelectGroup,
                onClearSelection = onClearSelection,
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
    organization: OrganizedGallery,
    thumbnailLoader: ThumbnailLoader,
    benchmarkTracker: GalleryBenchmarkTracker,
    onRefresh: () -> Unit,
    onManagePartialAccess: () -> Unit,
    isSyncing: Boolean,
    onGroupingChanged: (GroupingMode) -> Unit,
    onSortingChanged: (SortingMode) -> Unit,
    gridState: androidx.compose.foundation.lazy.grid.LazyGridState,
    onOpenMedia: (MediaItem) -> Unit,
    selectedKeys: Set<String>,
    onToggleSelection: (MediaItem) -> Unit,
    onSelectAll: () -> Unit,
    onSelectGroup: (MediaGroup) -> Unit,
    onClearSelection: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val selectionSummary = remember(selectedKeys, organization.orderedItems) {
        calculateSelectionSummary(
            organization.orderedItems.asSequence()
                .filter { mediaKey(it) in selectedKeys }
                .map(MediaItem::sizeBytes)
                .asIterable(),
        )
    }
    LaunchedEffect(organization.orderedItems) {
        benchmarkTracker.onFirstData(organization.orderedItems.size)
    }
    LaunchedEffect(gridState, organization.orderedItems) {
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
                groupingMode = organization.groupingMode,
                sortingMode = organization.sortingMode,
                onGroupingChanged = onGroupingChanged,
                onSortingChanged = onSortingChanged,
                selectionSummary = selectionSummary,
                onSelectAll = onSelectAll,
                onClearSelection = onClearSelection,
            )
        }
        organization.groups.forEach { group ->
            if (organization.groupingMode != GroupingMode.NONE) {
                item(key = "group:${group.key}", span = { GridItemSpan(maxLineSpan) }) {
                    GroupHeader(group, selectedKeys, onSelectGroup)
                }
            }
            items(
                items = group.items,
                key = { mediaKey(it) },
                contentType = { it.mediaType },
            ) { media ->
                MediaCell(
                    item = media,
                    thumbnailLoader = thumbnailLoader,
                    onThumbnailLoaded = { benchmarkTracker.onThumbnailLoaded(mediaKey(media)) },
                    onThumbnailFailed = { benchmarkTracker.onThumbnailFailed(mediaKey(media)) },
                    selected = mediaKey(media) in selectedKeys,
                    selectionActive = selectedKeys.isNotEmpty(),
                    onClick = {
                        if (selectedKeys.isEmpty()) onOpenMedia(media) else onToggleSelection(media)
                    },
                    onLongClick = { onToggleSelection(media) },
                )
            }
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
    groupingMode: GroupingMode,
    sortingMode: SortingMode,
    onGroupingChanged: (GroupingMode) -> Unit,
    onSortingChanged: (SortingMode) -> Unit,
    selectionSummary: com.linz.smartgallery.domain.selection.SelectionSummary,
    onSelectAll: () -> Unit,
    onClearSelection: () -> Unit,
) {
    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp)) {
        if (selectionSummary.count > 0) {
            SelectionBar(selectionSummary, onSelectAll, onClearSelection)
            Spacer(Modifier.height(12.dp))
        }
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
        Spacer(Modifier.height(8.dp))
        GalleryOrganizationControls(
            groupingMode,
            sortingMode,
            onGroupingChanged,
            onSortingChanged,
        )
    }
}

@Composable
private fun SelectionBar(
    summary: com.linz.smartgallery.domain.selection.SelectionSummary,
    onSelectAll: () -> Unit,
    onClearSelection: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.shapes.medium)
            .padding(12.dp),
    ) {
        Text(
            "${formatCount(summary.count.toLong())} selecionados · ${formatBytes(summary.knownSizeBytes)}",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
        )
        if (summary.unknownSizeCount > 0) {
            Text(
                "${formatCount(summary.unknownSizeCount.toLong())} sem tamanho conhecido",
                style = MaterialTheme.typography.bodySmall,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onSelectAll) { Text("Selecionar tudo") }
            OutlinedButton(onClick = onClearSelection) { Text("Limpar") }
        }
    }
}

@Composable
private fun GalleryOrganizationControls(
    groupingMode: GroupingMode,
    sortingMode: SortingMode,
    onGroupingChanged: (GroupingMode) -> Unit,
    onSortingChanged: (SortingMode) -> Unit,
) {
    var groupingExpanded by remember { androidx.compose.runtime.mutableStateOf(false) }
    var sortingExpanded by remember { androidx.compose.runtime.mutableStateOf(false) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box {
            OutlinedButton(onClick = { groupingExpanded = true }) {
                Text("Agrupar: ${groupingLabel(groupingMode)}")
            }
            DropdownMenu(expanded = groupingExpanded, onDismissRequest = { groupingExpanded = false }) {
                GroupingMode.entries.forEach { mode ->
                    DropdownMenuItem(
                        text = { Text(groupingLabel(mode)) },
                        onClick = { groupingExpanded = false; onGroupingChanged(mode) },
                    )
                }
            }
        }
        Box {
            OutlinedButton(onClick = { sortingExpanded = true }) {
                Text("Ordenar: ${sortingLabel(sortingMode)}")
            }
            DropdownMenu(expanded = sortingExpanded, onDismissRequest = { sortingExpanded = false }) {
                SortingMode.entries.forEach { mode ->
                    DropdownMenuItem(
                        text = { Text(sortingLabel(mode)) },
                        onClick = { sortingExpanded = false; onSortingChanged(mode) },
                    )
                }
            }
        }
    }
}

@Composable
private fun GroupHeader(
    group: MediaGroup,
    selectedKeys: Set<String>,
    onSelectGroup: (MediaGroup) -> Unit,
) {
    val selectedCount = remember(selectedKeys, group.items) {
        group.items.count { mediaKey(it) in selectedKeys }
    }
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 9.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(group.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Column(horizontalAlignment = Alignment.End) {
            Text(
                "${formatCount(group.items.size.toLong())} itens · ${formatBytes(group.totalSizeBytes)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedButton(
                onClick = { onSelectGroup(group) },
                enabled = selectedCount < group.items.size,
            ) {
                Text(if (selectedCount == 0) "Selecionar grupo" else "$selectedCount selecionados")
            }
        }
    }
}

private fun groupingLabel(mode: GroupingMode): String = when (mode) {
    GroupingMode.NONE -> "Nenhum"
    GroupingMode.YEAR -> "Ano"
    GroupingMode.MONTH -> "Mês"
    GroupingMode.DAY -> "Dia"
    GroupingMode.FOLDER -> "Pasta"
}

private fun sortingLabel(mode: SortingMode): String = when (mode) {
    SortingMode.NEWEST -> "Mais recentes"
    SortingMode.OLDEST -> "Mais antigos"
    SortingMode.LARGEST -> "Maiores"
    SortingMode.SMALLEST -> "Menores"
    SortingMode.NAME_ASC -> "Nome A–Z"
    SortingMode.NAME_DESC -> "Nome Z–A"
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MediaCell(
    item: MediaItem,
    thumbnailLoader: ThumbnailLoader,
    onThumbnailLoaded: () -> Unit,
    onThumbnailFailed: () -> Unit,
    selected: Boolean,
    selectionActive: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    var requestedSizePx by remember { mutableIntStateOf(0) }
    val durationLabel = remember(item.durationMs) {
        item.durationMs?.takeIf { it > 0L }?.let(::formatDuration)
    }
    Box(
        modifier = Modifier
            .aspectRatio(1f)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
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
        if (selected) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.32f)),
            )
            Text(
                text = "✓",
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(7.dp)
                    .background(MaterialTheme.colorScheme.primary, MaterialTheme.shapes.extraSmall)
                    .padding(horizontal = 7.dp, vertical = 2.dp),
                color = MaterialTheme.colorScheme.onPrimary,
                fontWeight = FontWeight.Bold,
            )
        } else if (selectionActive) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp)
                    .background(Color.Black.copy(alpha = 0.35f), MaterialTheme.shapes.extraSmall)
                    .padding(6.dp),
            )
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
private const val SELECTION_TAG = "MediaSelection"

private fun elapsedMillis(startedAtNanos: Long): Long =
    (System.nanoTime() - startedAtNanos) / 1_000_000L
