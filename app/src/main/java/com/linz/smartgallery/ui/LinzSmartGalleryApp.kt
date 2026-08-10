package com.linz.smartgallery.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.linz.smartgallery.R
import com.linz.smartgallery.domain.gallery.GroupingMode
import com.linz.smartgallery.domain.gallery.MediaGroup
import com.linz.smartgallery.domain.gallery.OrganizedGallery
import com.linz.smartgallery.domain.gallery.SortingMode
import com.linz.smartgallery.domain.model.MediaItem
import com.linz.smartgallery.domain.model.MediaLibrarySnapshot
import com.linz.smartgallery.domain.model.MediaType
import com.linz.smartgallery.domain.presentation.AlbumSummary
import com.linz.smartgallery.domain.presentation.GalleryDestination
import com.linz.smartgallery.domain.presentation.GalleryPresentation
import com.linz.smartgallery.domain.presentation.GalleryScope
import com.linz.smartgallery.domain.presentation.MediaFilter
import com.linz.smartgallery.domain.presentation.PeriodFilter
import com.linz.smartgallery.domain.presentation.SelectionDetails
import com.linz.smartgallery.domain.util.formatBytes
import com.linz.smartgallery.domain.util.formatDuration
import com.linz.smartgallery.media.permission.MediaAccessLevel
import com.linz.smartgallery.media.permission.MediaPermissionStatus
import com.linz.smartgallery.media.thumbnail.ThumbnailLoader
import com.linz.smartgallery.ui.gallery.GalleryBenchmarkTracker
import com.linz.smartgallery.ui.library.MediaLibraryUiState
import com.linz.smartgallery.ui.library.MediaLibraryViewModel
import com.linz.smartgallery.ui.viewer.MediaViewer
import java.text.DateFormat
import java.text.NumberFormat
import java.util.Date
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first

private enum class Picker { GROUPING, SORTING, MEDIA, PERIOD }

@OptIn(ExperimentalMaterial3Api::class)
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
    val allGridState = rememberLazyGridState()
    val albumGridState = rememberLazyGridState()
    val albumsGridState = rememberLazyGridState()
    var destination by rememberSaveable { mutableStateOf(GalleryDestination.ALL) }
    var viewerIndex by rememberSaveable { mutableIntStateOf(-1) }
    var viewerRequestedAt by remember { mutableLongStateOf(0L) }
    var albumsRequestedAt by remember { mutableLongStateOf(0L) }
    var selectedKeys by remember { mutableStateOf<Set<String>>(emptySet()) }
    var picker by remember { mutableStateOf<Picker?>(null) }
    var searchVisible by rememberSaveable { mutableStateOf(false) }
    var searchText by rememberSaveable { mutableStateOf("") }
    var detailsVisible by remember { mutableStateOf(false) }
    val success = uiState as? MediaLibraryUiState.Success
    val scope = success?.query?.scope
    val inAlbum = scope is GalleryScope.Album
    val visibleItems = success?.organization?.orderedItems.orEmpty()

    LaunchedEffect(searchText) {
        delay(300)
        viewModel.setSearch(searchText)
    }
    LaunchedEffect(visibleItems) {
        selectedKeys = selectedKeys.intersect(visibleItems.mapTo(HashSet(), ::mediaKey))
    }
    LaunchedEffect(success?.groupingMode, success?.sortingMode, success?.query) {
        if (success != null) (if (inAlbum) albumGridState else allGridState).scrollToItem(0)
    }
    BackHandler(enabled = inAlbum) {
        selectedKeys = emptySet()
        searchText = ""
        viewModel.showAllMedia()
    }

    if (success != null && viewerIndex in visibleItems.indices) {
        MediaViewer(
            items = visibleItems,
            initialIndex = viewerIndex,
            requestedAtNanos = viewerRequestedAt,
            onClose = { viewerIndex = -1 },
        )
        return
    }

    val selectedItems = remember(selectedKeys, visibleItems) {
        visibleItems.filter { mediaKey(it) in selectedKeys }
    }
    val selectionDetails = remember(selectedItems) { GalleryPresentation.selectionDetails(selectedItems) }

    Scaffold(
        modifier = modifier,
        topBar = {
            if (success != null) {
                Column {
                    GalleryTopBar(
                        title = when {
                            selectedKeys.isNotEmpty() -> "${formatCount(selectedKeys.size.toLong())} selecionados"
                            inAlbum -> scope.name
                            destination == GalleryDestination.ALBUMS -> "Álbuns"
                            else -> "LINZ Smart Gallery"
                        },
                        showBack = inAlbum,
                        selectionActive = selectedKeys.isNotEmpty(),
                        onBack = { selectedKeys = emptySet(); searchText = ""; viewModel.showAllMedia() },
                        onDetails = { detailsVisible = true },
                        onSelectAll = { selectedKeys = visibleItems.mapTo(LinkedHashSet(), ::mediaKey) },
                        onClearSelection = { selectedKeys = emptySet() },
                        onPick = { picker = it },
                        onSearch = { searchVisible = !searchVisible },
                        onRefresh = viewModel::refreshLibrary,
                    )
                    if (searchVisible && (destination == GalleryDestination.ALL || inAlbum)) {
                        TextField(
                            value = searchText,
                            onValueChange = { searchText = it },
                            placeholder = { Text("Buscar por nome") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }
            }
        },
        bottomBar = {
            if (success != null && !inAlbum && selectedKeys.isEmpty()) {
                NavigationBar {
                    NavigationBarItem(
                        selected = destination == GalleryDestination.ALL,
                        onClick = { destination = GalleryDestination.ALL; viewModel.showAllMedia() },
                        icon = { Text("▦") },
                        label = { Text("Tudo") },
                    )
                    NavigationBarItem(
                        selected = destination == GalleryDestination.ALBUMS,
                        onClick = { albumsRequestedAt = System.nanoTime(); destination = GalleryDestination.ALBUMS; viewModel.showAllMedia() },
                        icon = { Text("▣") },
                        label = { Text("Álbuns") },
                    )
                }
            }
        },
    ) { padding ->
        if (success != null && destination == GalleryDestination.ALBUMS && !inAlbum) {
            AlbumGrid(
                albums = success.albums,
                thumbnailLoader = thumbnailLoader,
                gridState = albumsGridState,
                requestedAtNanos = albumsRequestedAt,
                onOpen = { album -> viewModel.openAlbum(album.key, album.name) },
                modifier = Modifier.padding(padding),
            )
        } else {
            MediaLibraryContent(
                uiState = uiState,
                thumbnailLoader = thumbnailLoader,
                benchmarkTracker = benchmarkTracker,
                onRequestPermissions = onRequestPermissions,
                onOpenAppSettings = onOpenAppSettings,
                onRefresh = viewModel::refreshLibrary,
                gridState = if (inAlbum) albumGridState else allGridState,
                selectedKeys = selectedKeys,
                onToggleSelection = { item ->
                    val key = mediaKey(item)
                    selectedKeys = if (key in selectedKeys) selectedKeys - key else selectedKeys + key
                },
                onSelectGroup = { group -> selectedKeys = selectedKeys + group.items.map(::mediaKey) },
                onOpenMedia = { item ->
                    viewerRequestedAt = System.nanoTime()
                    viewerIndex = visibleItems.indexOfFirst { mediaKey(it) == mediaKey(item) }
                },
                modifier = Modifier.padding(padding),
            )
        }
    }

    picker?.let { active ->
        ChoiceDialog(
            title = pickerTitle(active),
            choices = pickerChoices(active),
            selected = pickerSelected(active, success),
            onDismiss = { picker = null },
            onSelect = { value ->
                when (active) {
                    Picker.GROUPING -> viewModel.setGroupingMode(GroupingMode.valueOf(value))
                    Picker.SORTING -> viewModel.setSortingMode(SortingMode.valueOf(value))
                    Picker.MEDIA -> viewModel.setMediaFilter(MediaFilter.valueOf(value))
                    Picker.PERIOD -> viewModel.setPeriodFilter(PeriodFilter.valueOf(value))
                }
                picker = null
            },
        )
    }
    if (detailsVisible) {
        SelectionDetailsDialog(selectionDetails, onDismiss = { detailsVisible = false })
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GalleryTopBar(
    title: String,
    showBack: Boolean,
    selectionActive: Boolean,
    onBack: () -> Unit,
    onDetails: () -> Unit,
    onSelectAll: () -> Unit,
    onClearSelection: () -> Unit,
    onPick: (Picker) -> Unit,
    onSearch: () -> Unit,
    onRefresh: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    TopAppBar(
        title = { Text(title, maxLines = 1) },
        navigationIcon = { if (showBack) TextButton(onClick = onBack) { Text("←") } },
        actions = {
            if (selectionActive) {
                TextButton(onClick = onDetails) { Text("Detalhes") }
                TextButton(onClick = onSelectAll) { Text("Tudo") }
                TextButton(onClick = onClearSelection) { Text("Limpar") }
            } else {
                TextButton(onClick = { expanded = true }) { Text("⋮", style = MaterialTheme.typography.headlineSmall) }
                DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                    DropdownMenuItem(text = { Text("Agrupar por") }, onClick = { expanded = false; onPick(Picker.GROUPING) })
                    DropdownMenuItem(text = { Text("Ordenar por") }, onClick = { expanded = false; onPick(Picker.SORTING) })
                    DropdownMenuItem(text = { Text("Filtrar por tipo") }, onClick = { expanded = false; onPick(Picker.MEDIA) })
                    DropdownMenuItem(text = { Text("Filtrar por período") }, onClick = { expanded = false; onPick(Picker.PERIOD) })
                    DropdownMenuItem(text = { Text("Buscar") }, onClick = { expanded = false; onSearch() })
                    DropdownMenuItem(text = { Text("Atualizar biblioteca") }, onClick = { expanded = false; onRefresh() })
                }
            }
        },
    )
}

@Composable
private fun MediaLibraryContent(
    uiState: MediaLibraryUiState,
    thumbnailLoader: ThumbnailLoader,
    benchmarkTracker: GalleryBenchmarkTracker,
    onRequestPermissions: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onRefresh: () -> Unit,
    gridState: LazyGridState,
    selectedKeys: Set<String>,
    onToggleSelection: (MediaItem) -> Unit,
    onSelectGroup: (MediaGroup) -> Unit,
    onOpenMedia: (MediaItem) -> Unit,
    modifier: Modifier,
) {
    when (uiState) {
        is MediaLibraryUiState.Success -> GalleryGrid(
            state = uiState,
            thumbnailLoader = thumbnailLoader,
            benchmarkTracker = benchmarkTracker,
            gridState = gridState,
            selectedKeys = selectedKeys,
            onToggleSelection = onToggleSelection,
            onSelectGroup = onSelectGroup,
            onOpenMedia = onOpenMedia,
            modifier = modifier,
        )
        is MediaLibraryUiState.Empty -> StateColumn(modifier) { Text("Biblioteca vazia"); Button(onClick = onRefresh) { Text("Atualizar") } }
        MediaLibraryUiState.PermissionRequired -> StateColumn(modifier) { PermissionContent(false, false, onRequestPermissions, onOpenAppSettings) }
        is MediaLibraryUiState.PermissionDenied -> StateColumn(modifier) { PermissionContent(true, uiState.openSettingsSuggested, onRequestPermissions, onOpenAppSettings) }
        MediaLibraryUiState.Unknown, MediaLibraryUiState.RequestingPermission, is MediaLibraryUiState.Loading -> StateColumn(modifier) { CircularProgressIndicator(); Text("Analisando biblioteca…") }
        is MediaLibraryUiState.Error -> StateColumn(modifier) { Text(uiState.message); Button(onClick = onRefresh) { Text("Tentar novamente") } }
    }
}

@Composable
private fun GalleryGrid(
    state: MediaLibraryUiState.Success,
    thumbnailLoader: ThumbnailLoader,
    benchmarkTracker: GalleryBenchmarkTracker,
    gridState: LazyGridState,
    selectedKeys: Set<String>,
    onToggleSelection: (MediaItem) -> Unit,
    onSelectGroup: (MediaGroup) -> Unit,
    onOpenMedia: (MediaItem) -> Unit,
    modifier: Modifier,
) {
    val organization = state.organization
    var fastScrolling by remember { mutableStateOf(false) }
    LaunchedEffect(organization.orderedItems) { benchmarkTracker.onFirstData(organization.orderedItems.size) }
    LaunchedEffect(gridState, organization.orderedItems) {
        snapshotFlow {
            gridState.layoutInfo.visibleItemsInfo.mapNotNull { it.key as? String }
                .filter { it.startsWith("media:") }.toSet()
        }.first { it.isNotEmpty() }.also(benchmarkTracker::onInitialViewport)
        delay(5_000L)
        benchmarkTracker.onInitialViewportTimeout()
    }
    Box(modifier.fillMaxSize()) {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(104.dp),
            state = gridState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(4.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            item(key = "context", span = { GridItemSpan(maxLineSpan) }) {
                GalleryContextHeader(state)
            }
            organization.groups.forEach { group ->
                if (organization.groupingMode != GroupingMode.NONE) {
                    item(key = "group:${group.key}", span = { GridItemSpan(maxLineSpan) }) {
                        GroupHeader(group, selectedKeys) { onSelectGroup(group) }
                    }
                }
                items(group.items, key = { mediaKey(it) }, contentType = { it.mediaType }) { media ->
                    MediaCell(
                        item = media,
                        thumbnailLoader = thumbnailLoader,
                        selected = mediaKey(media) in selectedKeys,
                        selectionActive = selectedKeys.isNotEmpty(),
                        allowThumbnail = !fastScrolling,
                        onLoaded = { benchmarkTracker.onThumbnailLoaded(mediaKey(media)) },
                        onFailed = { benchmarkTracker.onThumbnailFailed(mediaKey(media)) },
                        onClick = { if (selectedKeys.isEmpty()) onOpenMedia(media) else onToggleSelection(media) },
                        onLongClick = { onToggleSelection(media) },
                    )
                }
            }
        }
        if (organization.orderedItems.isNotEmpty()) FastScroller(organization, gridState) { fastScrolling = it }
    }
}

@Composable
private fun GalleryContextHeader(state: MediaLibraryUiState.Success) {
    Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("${formatCount(state.organization.orderedItems.size.toLong())} mídias", style = MaterialTheme.typography.titleMedium)
        if (state.isSyncing) Text("Atualizando…", color = MaterialTheme.colorScheme.primary)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (state.query.mediaFilter != MediaFilter.ALL) FilterChip(true, {}, { Text(mediaFilterLabel(state.query.mediaFilter)) })
            if (state.query.periodFilter != PeriodFilter.ANY) FilterChip(true, {}, { Text(periodLabel(state.query.periodFilter)) })
            if (state.query.search.isNotBlank()) FilterChip(true, {}, { Text("Busca: ${state.query.search}") })
        }
        if (state.organization.orderedItems.isEmpty()) {
            Text(emptyMessage(state), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun AlbumGrid(
    albums: List<AlbumSummary>,
    thumbnailLoader: ThumbnailLoader,
    gridState: LazyGridState,
    requestedAtNanos: Long,
    onOpen: (AlbumSummary) -> Unit,
    modifier: Modifier,
) {
    if (albums.isEmpty()) return StateColumn(modifier) { Text("Nenhum álbum encontrado.") }
    var firstCoverLogged by remember(albums) { mutableStateOf(false) }
    LaunchedEffect(albums, requestedAtNanos) {
        if (requestedAtNanos > 0L) android.util.Log.i("AlbumBenchmark", "Album cards available: ${elapsedMillis(requestedAtNanos)} ms, ${albums.size} albums")
    }
    LazyVerticalGrid(
        columns = GridCells.Adaptive(156.dp),
        state = gridState,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(albums, key = AlbumSummary::key, contentType = { "album" }) { album ->
            AlbumCard(
                album,
                thumbnailLoader,
                onLoaded = {
                    if (!firstCoverLogged && requestedAtNanos > 0L) {
                        firstCoverLogged = true
                        android.util.Log.i("AlbumBenchmark", "First album cover: ${elapsedMillis(requestedAtNanos)} ms")
                    }
                },
            ) { onOpen(album) }
        }
    }
}

@Composable
private fun AlbumCard(album: AlbumSummary, loader: ThumbnailLoader, onLoaded: () -> Unit, onClick: () -> Unit) {
    var size by remember { mutableIntStateOf(0) }
    Card(onClick = onClick) {
        Column {
            Box(Modifier.fillMaxWidth().aspectRatio(1f).onSizeChanged { size = it.width }) {
                if (size > 0) loader.Thumbnail(album.cover, size, album.name, onLoaded, {}, Modifier.fillMaxSize())
            }
            Column(Modifier.padding(10.dp)) {
                Text(album.name, fontWeight = FontWeight.SemiBold, maxLines = 1)
                Text("${formatCount(album.itemCount.toLong())} itens", style = MaterialTheme.typography.bodySmall)
                Text(formatBytes(album.totalSizeBytes), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun GroupHeader(group: MediaGroup, selectedKeys: Set<String>, onSelect: () -> Unit) {
    val selected = remember(selectedKeys, group.items) { group.items.count { mediaKey(it) in selectedKeys } }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column { Text(group.title, fontWeight = FontWeight.SemiBold); Text("${formatCount(group.items.size.toLong())} itens · ${formatBytes(group.totalSizeBytes)}", style = MaterialTheme.typography.bodySmall) }
        TextButton(onClick = onSelect, enabled = selected < group.items.size) { Text(if (selected == 0) "Selecionar grupo" else "$selected selecionados") }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MediaCell(
    item: MediaItem,
    thumbnailLoader: ThumbnailLoader,
    selected: Boolean,
    selectionActive: Boolean,
    allowThumbnail: Boolean,
    onLoaded: () -> Unit,
    onFailed: () -> Unit,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    var size by remember { mutableIntStateOf(0) }
    val duration = remember(item.durationMs) { item.durationMs?.takeIf { it > 0 }?.let(::formatDuration) }
    Box(
        Modifier.aspectRatio(1f).combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .onSizeChanged { size = minOf(it.width, it.height) }.clip(MaterialTheme.shapes.extraSmall),
    ) {
        if (size > 0 && allowThumbnail) thumbnailLoader.Thumbnail(item, size, item.displayName, onLoaded, onFailed, Modifier.fillMaxSize())
        else Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceVariant))
        if (item.mediaType == MediaType.VIDEO) Text(
            "▶ ${duration.orEmpty()}",
            color = Color.White,
            modifier = Modifier.align(Alignment.BottomEnd).padding(5.dp).background(Color.Black.copy(alpha = .68f)).padding(4.dp),
        )
        if (selected) {
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.primary.copy(alpha = .32f)))
            Text("✓", color = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.align(Alignment.TopEnd).padding(7.dp).background(MaterialTheme.colorScheme.primary).padding(5.dp))
        } else if (selectionActive) Box(Modifier.align(Alignment.TopEnd).padding(8.dp).width(12.dp).height(12.dp).background(Color.Black.copy(alpha = .35f)))
    }
}

@Composable
private fun FastScroller(
    organization: OrganizedGallery,
    gridState: LazyGridState,
    onDraggingChanged: (Boolean) -> Unit,
) {
    var heightPx by remember { mutableIntStateOf(1) }
    var dragProgress by remember { mutableFloatStateOf(0f) }
    var dragging by remember { mutableStateOf(false) }
    var targetIndex by remember { mutableIntStateOf(-1) }
    var lastSeekNanos by remember { mutableLongStateOf(0L) }
    val totalLazyItems = organization.orderedItems.size + organization.groups.size + 1
    LaunchedEffect(targetIndex) {
        if (targetIndex >= 0) gridState.scrollToItem(targetIndex.coerceAtMost(totalLazyItems - 1))
    }
    fun seek(y: Float) {
        dragProgress = (y / heightPx).coerceIn(0f, 1f)
        val now = System.nanoTime()
        if (now - lastSeekNanos < 300_000_000L) return
        lastSeekNanos = now
        targetIndex = (dragProgress * (totalLazyItems - 1)).toInt()
    }
    val position = if (dragging) dragProgress else (gridState.firstVisibleItemIndex.toFloat() / totalLazyItems.coerceAtLeast(1)).coerceIn(0f, 1f)
    val mediaIndex = (position * organization.orderedItems.lastIndex.coerceAtLeast(0)).toInt()
    Box(Modifier.fillMaxSize()) {
        if (dragging) {
            Text(
                GalleryPresentation.fastScrollLabel(organization.orderedItems[mediaIndex], organization.groupingMode, organization.sortingMode),
                modifier = Modifier.align(Alignment.CenterEnd).padding(end = 48.dp).background(MaterialTheme.colorScheme.inverseSurface, MaterialTheme.shapes.small).padding(10.dp),
                color = MaterialTheme.colorScheme.inverseOnSurface,
            )
        }
        Box(
            Modifier.align(Alignment.CenterEnd).fillMaxHeight().width(40.dp).onSizeChanged { heightPx = it.height }
                .pointerInput(totalLazyItems) {
                    detectVerticalDragGestures(
                        onDragStart = { dragging = true; onDraggingChanged(true); seek(it.y) },
                        onVerticalDrag = { change, _ -> change.consume(); seek(change.position.y) },
                        onDragEnd = {
                            targetIndex = (dragProgress * (totalLazyItems - 1)).toInt()
                            dragging = false
                            onDraggingChanged(false)
                            android.util.Log.i("GalleryFastScroll", "Fast scroll completed: target=$targetIndex, total=$totalLazyItems")
                        },
                        onDragCancel = { dragging = false; onDraggingChanged(false) },
                    )
                },
        ) {
            Box(
                Modifier.align(Alignment.TopEnd)
                    .graphicsLayer { translationY = (heightPx.toFloat() - size.height).coerceAtLeast(0f) * position }
                    .padding(end = 4.dp)
                    .width(8.dp).height(48.dp).background(MaterialTheme.colorScheme.primary, MaterialTheme.shapes.small),
            )
        }
    }
}

@Composable
private fun SelectionDetailsDialog(details: SelectionDetails, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("Fechar") } },
        title = { Text(if (details.totalCount == 1) "Detalhes" else "Detalhes da seleção") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("${formatCount(details.totalCount.toLong())} ${plural(details.totalCount, "item", "itens")}", style = MaterialTheme.typography.titleMedium)
                Text("Tamanho total", style = MaterialTheme.typography.labelLarge)
                Text(formatBytes(details.totalSizeBytes), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                if (details.unknownSizeCount > 0) Text("${details.unknownSizeCount} sem tamanho conhecido")
                Text("${details.imageCount} ${plural(details.imageCount, "imagem", "imagens")} · ${details.videoCount} ${plural(details.videoCount, "vídeo", "vídeos")} · ${details.gifCount} ${plural(details.gifCount, "GIF", "GIFs")}")
                if (details.oldestDateMillis != null) Text("Mais antiga: ${formatDate(details.oldestDateMillis)}")
                if (details.newestDateMillis != null) Text("Mais recente: ${formatDate(details.newestDateMillis)}")
                Text("${details.folderCount} ${plural(details.folderCount, "álbum/pasta", "álbuns/pastas")}")
                details.commonFolder?.let { Text("Pasta: $it") }
                details.commonMimeType?.let { Text("Tipo: $it") }
            }
        },
    )
}

@Composable
private fun ChoiceDialog(title: String, choices: List<Pair<String, String>>, selected: String?, onDismiss: () -> Unit, onSelect: (String) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
        title = { Text(title) },
        text = { Column { choices.forEach { (value, label) -> TextButton(onClick = { onSelect(value) }, Modifier.fillMaxWidth()) { Text(if (value == selected) "✓ $label" else label) } } } },
    )
}

private fun pickerTitle(picker: Picker) = when (picker) { Picker.GROUPING -> "Agrupar por"; Picker.SORTING -> "Ordenar por"; Picker.MEDIA -> "Filtrar por tipo"; Picker.PERIOD -> "Filtrar por período" }
private fun pickerChoices(picker: Picker): List<Pair<String, String>> = when (picker) {
    Picker.GROUPING -> GroupingMode.entries.map { it.name to groupingLabel(it) }
    Picker.SORTING -> SortingMode.entries.map { it.name to sortingLabel(it) }
    Picker.MEDIA -> MediaFilter.entries.map { it.name to mediaFilterLabel(it) }
    Picker.PERIOD -> PeriodFilter.entries.map { it.name to periodLabel(it) }
}
private fun pickerSelected(picker: Picker, state: MediaLibraryUiState.Success?): String? = when (picker) {
    Picker.GROUPING -> state?.groupingMode?.name
    Picker.SORTING -> state?.sortingMode?.name
    Picker.MEDIA -> state?.query?.mediaFilter?.name
    Picker.PERIOD -> state?.query?.periodFilter?.name
}
private fun groupingLabel(mode: GroupingMode) = when (mode) { GroupingMode.NONE -> "Sem agrupamento"; GroupingMode.YEAR -> "Ano"; GroupingMode.MONTH -> "Mês"; GroupingMode.DAY -> "Dia"; GroupingMode.FOLDER -> "Pasta/álbum" }
private fun sortingLabel(mode: SortingMode) = when (mode) { SortingMode.NEWEST -> "Mais recentes"; SortingMode.OLDEST -> "Mais antigos"; SortingMode.LARGEST -> "Maiores"; SortingMode.SMALLEST -> "Menores"; SortingMode.NAME_ASC -> "Nome A–Z"; SortingMode.NAME_DESC -> "Nome Z–A" }
private fun mediaFilterLabel(filter: MediaFilter) = when (filter) { MediaFilter.ALL -> "Todos"; MediaFilter.IMAGES -> "Imagens"; MediaFilter.VIDEOS -> "Vídeos"; MediaFilter.GIFS -> "GIFs" }
private fun periodLabel(filter: PeriodFilter) = when (filter) { PeriodFilter.ANY -> "Qualquer período"; PeriodFilter.TODAY -> "Hoje"; PeriodFilter.LAST_7_DAYS -> "Últimos 7 dias"; PeriodFilter.LAST_30_DAYS -> "Últimos 30 dias"; PeriodFilter.THIS_YEAR -> "Este ano" }
private fun emptyMessage(state: MediaLibraryUiState.Success): String = when {
    state.query.search.isNotBlank() -> "Nenhum resultado para esta busca."
    state.query.mediaFilter == MediaFilter.GIFS -> "Nenhum GIF encontrado neste contexto."
    state.query.mediaFilter == MediaFilter.VIDEOS -> "Nenhum vídeo encontrado neste contexto."
    state.query.scope is GalleryScope.Album -> "Nenhuma mídia encontrada neste álbum."
    else -> "Nenhuma mídia corresponde aos filtros."
}

@Composable
private fun PermissionContent(denied: Boolean, settings: Boolean, request: () -> Unit, openSettings: () -> Unit) {
    Text(if (denied) "Acesso não autorizado" else "Acesso à biblioteca necessário", style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
    Spacer(Modifier.height(16.dp))
    Button(onClick = if (settings) openSettings else request) { Text(if (settings) "Abrir configurações" else "Permitir acesso") }
}

@Composable
private fun StateColumn(modifier: Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center, content = content)
}

private fun formatDate(millis: Long): String = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(millis))
private fun elapsedMillis(startedAt: Long): Long = (System.nanoTime() - startedAt) / 1_000_000L
private fun formatCount(count: Long): String = NumberFormat.getIntegerInstance().format(count)
private fun plural(count: Int, singular: String, plural: String): String = if (count == 1) singular else plural
private fun mediaKey(item: MediaItem): String = "media:${item.mediaType}:${item.id}"
