package com.linz.smartgallery.ui.library

import android.app.Activity
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.linz.smartgallery.data.repository.MediaRepository
import com.linz.smartgallery.data.preferences.GalleryPreferencesStore
import com.linz.smartgallery.domain.gallery.GalleryOrganizer
import com.linz.smartgallery.domain.gallery.GroupingMode
import com.linz.smartgallery.domain.gallery.OrganizedGallery
import com.linz.smartgallery.domain.gallery.SortingMode
import com.linz.smartgallery.domain.model.MediaLibrarySnapshot
import com.linz.smartgallery.domain.presentation.AlbumSummary
import com.linz.smartgallery.domain.presentation.AlbumSortMode
import com.linz.smartgallery.domain.presentation.GalleryPresentation
import com.linz.smartgallery.domain.presentation.GalleryQuery
import com.linz.smartgallery.domain.presentation.GalleryScope
import com.linz.smartgallery.domain.presentation.MediaFilter
import com.linz.smartgallery.domain.presentation.PeriodFilter
import com.linz.smartgallery.media.permission.MediaAccessLevel
import com.linz.smartgallery.media.permission.MediaPermissionManager
import com.linz.smartgallery.media.permission.MediaPermissionStatus
import com.linz.smartgallery.domain.model.MediaItem
import com.linz.smartgallery.operations.BatchOperationResult
import com.linz.smartgallery.operations.MediaOperationCoordinator
import com.linz.smartgallery.operations.MediaOperationRequest
import com.linz.smartgallery.operations.MediaOperationType
import com.linz.smartgallery.operations.OperationExecutionStep
import com.linz.smartgallery.operations.OperationItemResult
import com.linz.smartgallery.operations.OperationValidationResult
import com.linz.smartgallery.operations.toOperationSubject
import com.linz.smartgallery.safety.SessionSafetyManager
import com.linz.smartgallery.ui.operations.MediaOperationUiState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.launch

@OptIn(FlowPreview::class)
class MediaLibraryViewModel(
    private val permissionManager: MediaPermissionManager,
    private val repository: MediaRepository,
    private val preferencesStore: GalleryPreferencesStore,
    private val operationCoordinator: MediaOperationCoordinator,
    private val sessionSafetyManager: SessionSafetyManager,
) : ViewModel() {
    private val mutableUiState = MutableStateFlow<MediaLibraryUiState>(MediaLibraryUiState.Unknown)
    val uiState: StateFlow<MediaLibraryUiState> = mutableUiState.asStateFlow()
    private val mutableOperationState = MutableStateFlow<MediaOperationUiState>(MediaOperationUiState.Idle)
    val operationState: StateFlow<MediaOperationUiState> = mutableOperationState.asStateFlow()
    private val mutableAndroidConsentRequests = MutableSharedFlow<android.app.PendingIntent>(extraBufferCapacity = 1)
    val androidConsentRequests: SharedFlow<android.app.PendingIntent> = mutableAndroidConsentRequests

    private var permissionRequestCount = 0
    private var syncJob: Job? = null
    private var organizationJob: Job? = null
    private var albumJob: Job? = null
    private val initialPreferences = preferencesStore.read()
    private var groupingMode = initialPreferences.groupingMode
    private var sortingMode = initialPreferences.sortingMode
    private var query = GalleryQuery(mediaFilter = initialPreferences.mediaFilter)
    private var mediaGridColumns = initialPreferences.mediaGridColumns
    private var albumGridColumns = initialPreferences.albumGridColumns
    private var albumSortMode = initialPreferences.albumSortMode
    private var cachedOrganization: OrganizedGallery? = null
    private var cachedItems: List<com.linz.smartgallery.domain.model.MediaItem>? = null
    private var cachedQuery: GalleryQuery? = null
    private var cachedAlbumItems: List<com.linz.smartgallery.domain.model.MediaItem>? = null
    private var cachedAlbums: List<AlbumSummary> = emptyList()
    private var cachedAlbumSortMode: AlbumSortMode? = null

    init {
        viewModelScope.launch {
            repository.mediaStoreChanges.debounce(1_500L).collect {
                val status = permissionManager.currentStatus()
                if (status.hasAnyAccess) synchronizeKeepingContent(status)
            }
        }
    }

    fun permissionsToRequest(): Array<String> = permissionManager.permissionsToRequest()

    fun onPermissionRequestStarted() {
        permissionRequestCount++
        syncJob?.cancel()
        mutableUiState.value = MediaLibraryUiState.RequestingPermission
    }

    fun onPermissionRequestCompleted(activity: Activity) {
        val permissionStatus = permissionManager.currentStatus()
        if (permissionStatus.hasAnyAccess) {
            loadCacheThenSync(permissionStatus)
        } else {
            mutableUiState.value = MediaLibraryUiState.PermissionDenied(
                openSettingsSuggested = permissionRequestCount >= 2 &&
                    !permissionManager.shouldShowAnyRationale(activity),
            )
        }
    }

    fun refreshPermissionAndLibrary() {
        val permissionStatus = permissionManager.currentStatus()
        if (permissionStatus.hasAnyAccess) {
            val loadedStatus = when (val state = mutableUiState.value) {
                is MediaLibraryUiState.Success -> state.permissionStatus
                is MediaLibraryUiState.Empty -> state.permissionStatus
                else -> null
            }
            if (loadedStatus == permissionStatus) return
            loadCacheThenSync(permissionStatus)
        } else if (permissionRequestCount == 0) {
            syncJob?.cancel()
            mutableUiState.value = MediaLibraryUiState.PermissionRequired
        } else {
            syncJob?.cancel()
            mutableUiState.value = MediaLibraryUiState.PermissionDenied(
                openSettingsSuggested = permissionRequestCount >= 2,
            )
        }
    }

    fun refreshLibrary() {
        val status = permissionManager.currentStatus()
        if (status.hasAnyAccess) synchronizeKeepingContent(status) else {
            mutableUiState.value = MediaLibraryUiState.PermissionDenied(
                openSettingsSuggested = permissionRequestCount >= 2,
            )
        }
    }

    fun setGroupingMode(mode: GroupingMode) {
        if (groupingMode == mode) return
        groupingMode = mode
        persistAndReorganize()
    }

    fun setSortingMode(mode: SortingMode) {
        if (sortingMode == mode) return
        sortingMode = mode
        persistAndReorganize()
    }

    fun setMediaFilter(filter: MediaFilter) {
        if (query.mediaFilter == filter) return
        query = query.copy(mediaFilter = filter)
        persistPreferences()
        reorganizeCurrent()
    }

    fun setPeriodFilter(filter: PeriodFilter) {
        if (query.periodFilter == filter) return
        query = query.copy(periodFilter = filter)
        reorganizeCurrent()
    }

    fun setSearch(search: String) {
        if (query.search == search) return
        query = query.copy(search = search)
        reorganizeCurrent()
    }

    fun openAlbum(key: String, name: String) {
        query = query.copy(scope = GalleryScope.Album(key, name), search = "")
        reorganizeCurrent()
    }

    fun showAllMedia() {
        if (query.scope == GalleryScope.AllMedia) return
        query = query.copy(scope = GalleryScope.AllMedia, search = "")
        reorganizeCurrent()
    }

    fun setMediaGridColumns(columns: Int) {
        val safe = columns.coerceIn(2, 6)
        if (safe == mediaGridColumns) return
        mediaGridColumns = safe
        persistPreferences()
        updatePresentationPreferences()
    }

    fun setAlbumGridColumns(columns: Int) {
        val safe = columns.coerceIn(2, 4)
        if (safe == albumGridColumns) return
        albumGridColumns = safe
        persistPreferences()
        updatePresentationPreferences()
    }

    fun setAlbumSortMode(mode: AlbumSortMode) {
        if (mode == albumSortMode) return
        albumSortMode = mode
        persistPreferences()
        albumJob?.cancel()
        albumJob = viewModelScope.launch {
            val state = mutableUiState.value as? MediaLibraryUiState.Success ?: return@launch
            val startedAt = System.nanoTime()
            val sorted = withContext(Dispatchers.Default) { GalleryPresentation.sortAlbums(state.albums, mode) }
            cachedAlbums = sorted
            cachedAlbumSortMode = mode
            mutableUiState.value = state.copy(albums = sorted, albumSortMode = mode)
            Log.i(TAG, "Album sorting completed: mode=$mode, albums=${sorted.size}, elapsed=${(System.nanoTime() - startedAt) / 1_000_000L} ms")
        }
    }

    fun requestOperation(
        type: MediaOperationType,
        items: List<MediaItem>,
        destinationRelativePath: String? = null,
        requestedDisplayName: String? = null,
    ) {
        if (mutableOperationState.value !is MediaOperationUiState.Idle &&
            mutableOperationState.value !is MediaOperationUiState.Completed &&
            mutableOperationState.value !is MediaOperationUiState.Rejected
        ) return
        viewModelScope.launch {
            mutableOperationState.value = MediaOperationUiState.Validating(type, items.size)
            when (val validation = operationCoordinator.validate(
                MediaOperationRequest(type, items.map(MediaItem::toOperationSubject), destinationRelativePath, requestedDisplayName),
            )) {
                is OperationValidationResult.Invalid -> mutableOperationState.value = MediaOperationUiState.Rejected(validation.failures)
                is OperationValidationResult.Valid -> {
                    if (type == MediaOperationType.RESTORE_FROM_TRASH || !sessionSafetyManager.shouldAskInternalConfirmation(type)) {
                        executeValidatedOperation(validation.operation)
                    } else {
                        mutableOperationState.value = MediaOperationUiState.Confirming(
                            validation.operation,
                            SessionSafetyManager.canSuppress(type),
                        )
                    }
                }
            }
        }
    }

    fun confirmOperation(suppressForSession: Boolean) {
        val confirmation = mutableOperationState.value as? MediaOperationUiState.Confirming ?: return
        if (suppressForSession) sessionSafetyManager.suppressInternalConfirmationForSession(confirmation.operation.type)
        viewModelScope.launch { executeValidatedOperation(confirmation.operation) }
    }

    fun cancelOperationConfirmation() {
        if (mutableOperationState.value is MediaOperationUiState.Confirming) {
            mutableOperationState.value = MediaOperationUiState.Idle
        }
    }

    fun onAndroidConsentResult(granted: Boolean) {
        val awaiting = mutableOperationState.value as? MediaOperationUiState.AwaitingAndroid ?: return
        viewModelScope.launch {
            mutableOperationState.value = MediaOperationUiState.Running(awaiting.type, awaiting.itemCount)
            handleExecutionStep(operationCoordinator.resumeAfterAndroidConsent(granted))
        }
    }

    fun undoTrash(result: BatchOperationResult) {
        if (result.type != MediaOperationType.TRASH || result.successCount == 0) return
        // Verification returns the current trashed MediaStore metadata. Revalidate that exact
        // state instead of reusing the older Room selection snapshot.
        viewModelScope.launch { requestRestoreSubjects(result) }
    }

    fun acknowledgeOperationResult() {
        if (mutableOperationState.value is MediaOperationUiState.Completed ||
            mutableOperationState.value is MediaOperationUiState.Rejected
        ) mutableOperationState.value = MediaOperationUiState.Idle
    }

    private fun persistAndReorganize() {
        persistPreferences()
        reorganizeCurrent()
    }

    private fun persistPreferences() {
        preferencesStore.write(
            groupingMode,
            sortingMode,
            query.mediaFilter,
            mediaGridColumns,
            albumGridColumns,
            albumSortMode,
        )
    }

    private fun updatePresentationPreferences() {
        val state = mutableUiState.value as? MediaLibraryUiState.Success ?: return
        mutableUiState.value = state.copy(
            mediaGridColumns = mediaGridColumns,
            albumGridColumns = albumGridColumns,
            albumSortMode = albumSortMode,
        )
    }

    private fun reorganizeCurrent() {
        val state = mutableUiState.value as? MediaLibraryUiState.Success ?: return
        organizationJob?.cancel()
        organizationJob = viewModelScope.launch {
            val startedAt = System.nanoTime()
            cachedOrganization = null
            val organization = organizationFor(state.snapshot)
            mutableUiState.value = state.copy(
                organization = organization,
                groupingMode = groupingMode,
                sortingMode = sortingMode,
                query = query,
            )
            Log.i(TAG, "Gallery organization completed: grouping=$groupingMode, sorting=$sortingMode, total=${(System.nanoTime() - startedAt) / 1_000_000L} ms")
        }
    }

    private fun loadCacheThenSync(permissionStatus: MediaPermissionStatus) {
        syncJob?.cancel()
        syncJob = viewModelScope.launch {
            try {
                val cached = repository.loadCachedLibrary(accessScope(permissionStatus))
                if (cached == null) {
                    mutableUiState.value = MediaLibraryUiState.Loading(permissionStatus)
                } else {
                    publish(permissionStatus, cached, isSyncing = true)
                }
                val result = repository.synchronize(
                    permissionStatus.canReadImages,
                    permissionStatus.canReadVideos,
                    accessScope(permissionStatus),
                )
                publish(permissionStatus, result.snapshot ?: cached ?: return@launch, isSyncing = false)
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: SecurityException) {
                handleSecurityException(exception)
            } catch (exception: Exception) {
                handleSyncFailure(permissionStatus, exception)
            }
        }
    }

    private fun synchronizeKeepingContent(permissionStatus: MediaPermissionStatus) {
        if (syncJob?.isActive == true) return
        syncJob = viewModelScope.launch {
            val existing = currentSnapshot()
            if (existing != null) publish(permissionStatus, existing, isSyncing = true)
            try {
                val result = repository.synchronize(
                    permissionStatus.canReadImages,
                    permissionStatus.canReadVideos,
                    accessScope(permissionStatus),
                )
                publish(
                    permissionStatus,
                    result.snapshot ?: existing ?: repository.loadCachedLibrary(accessScope(permissionStatus)) ?: return@launch,
                    isSyncing = false,
                )
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: SecurityException) {
                handleSecurityException(exception)
            } catch (exception: Exception) {
                Log.e(TAG, "Background media synchronization failed", exception)
                existing?.let { publish(permissionStatus, it, isSyncing = false) }
                    ?: handleSyncFailure(permissionStatus, exception)
            }
        }
    }

    private fun currentSnapshot(): MediaLibrarySnapshot? = when (val state = mutableUiState.value) {
        is MediaLibraryUiState.Success -> state.snapshot
        is MediaLibraryUiState.Empty -> state.snapshot
        else -> null
    }

    private suspend fun publish(
        permissionStatus: MediaPermissionStatus,
        snapshot: MediaLibrarySnapshot,
        isSyncing: Boolean,
    ) {
        val firstContent = mutableUiState.value !is MediaLibraryUiState.Success
        val canPreviewLoadedOrder = firstContent &&
            query.scope == GalleryScope.AllMedia && query.mediaFilter == MediaFilter.ALL &&
            query.periodFilter == PeriodFilter.ANY && query.search.isBlank() &&
            (groupingMode != GroupingMode.NONE || sortingMode != SortingMode.NEWEST)
        val organization = if (canPreviewLoadedOrder) {
            GalleryOrganizer.loadedOrder(snapshot.items)
        } else if (snapshot.stats.totalCount > 0L) {
            organizationFor(snapshot)
        } else null
        mutableUiState.value = if (snapshot.stats.totalCount == 0L) {
            MediaLibraryUiState.Empty(permissionStatus, snapshot, isSyncing)
        } else {
            MediaLibraryUiState.Success(
                permissionStatus = permissionStatus,
                snapshot = snapshot,
                isSyncing = isSyncing,
                organization = requireNotNull(organization),
                groupingMode = groupingMode,
                sortingMode = sortingMode,
                query = query,
                albums = if (cachedAlbumItems === snapshot.items) cachedAlbums else emptyList(),
                mediaGridColumns = mediaGridColumns,
                albumGridColumns = albumGridColumns,
                albumSortMode = albumSortMode,
            )
        }
        if (canPreviewLoadedOrder) {
            organizationJob?.cancel()
            organizationJob = viewModelScope.launch {
                val startedAt = System.nanoTime()
                delay(750L)
                val current = mutableUiState.value as? MediaLibraryUiState.Success ?: return@launch
                val organized = organizationFor(snapshot)
                if (current.snapshot.items === snapshot.items) {
                    mutableUiState.value = current.copy(organization = organized, groupingMode = groupingMode, sortingMode = sortingMode)
                    Log.i(TAG, "Deferred initial organization completed: grouping=$groupingMode, sorting=$sortingMode, total=${(System.nanoTime() - startedAt) / 1_000_000L} ms")
                }
            }
        }
        if (snapshot.stats.totalCount > 0L && cachedAlbumItems !== snapshot.items) {
            albumJob?.cancel()
            albumJob = viewModelScope.launch {
                val albums = albumsFor(snapshot)
                val current = mutableUiState.value as? MediaLibraryUiState.Success ?: return@launch
                if (current.snapshot.items === snapshot.items) mutableUiState.value = current.copy(albums = albums)
            }
        }
    }

    private suspend fun organizationFor(snapshot: MediaLibrarySnapshot): OrganizedGallery {
        val existing = cachedOrganization
        if (cachedItems === snapshot.items && cachedQuery == query && existing?.groupingMode == groupingMode && existing.sortingMode == sortingMode) {
            return existing
        }
        return withContext(Dispatchers.Default) {
            GalleryOrganizer.organize(
                GalleryPresentation.filter(snapshot.items, query),
                groupingMode,
                sortingMode,
            )
        }.also {
            cachedItems = snapshot.items
            cachedQuery = query
            cachedOrganization = it
        }
    }

    private suspend fun albumsFor(snapshot: MediaLibrarySnapshot): List<AlbumSummary> {
        if (cachedAlbumItems === snapshot.items && cachedAlbumSortMode == albumSortMode) return cachedAlbums
        val startedAt = System.nanoTime()
        return withContext(Dispatchers.Default) { GalleryPresentation.albums(snapshot.items, albumSortMode) }.also {
            cachedAlbumItems = snapshot.items
            cachedAlbums = it
            cachedAlbumSortMode = albumSortMode
            Log.i(TAG, "Album aggregation completed: albums=${it.size}, items=${snapshot.items.size}, total=${(System.nanoTime() - startedAt) / 1_000_000L} ms")
        }
    }

    private fun handleSecurityException(exception: SecurityException) {
        Log.w(TAG, "MediaStore permission changed during synchronization", exception)
        val latest = permissionManager.currentStatus()
        mutableUiState.value = if (latest.level == MediaAccessLevel.DENIED) {
            MediaLibraryUiState.PermissionDenied(permissionRequestCount >= 2)
        } else {
            MediaLibraryUiState.Error(latest, "O acesso à biblioteca mudou durante a consulta.")
        }
    }

    private fun handleSyncFailure(status: MediaPermissionStatus, exception: Exception) {
        Log.e(TAG, "Media synchronization failed", exception)
        mutableUiState.value = MediaLibraryUiState.Error(
            status,
            "Não foi possível analisar a biblioteca.",
        )
    }

    private fun accessScope(status: MediaPermissionStatus): String =
        "${status.level}:${status.canReadImages}:${status.canReadVideos}"

    class Factory(
        private val permissionManager: MediaPermissionManager,
        private val repository: MediaRepository,
        private val preferencesStore: GalleryPreferencesStore,
        private val operationCoordinator: MediaOperationCoordinator,
        private val sessionSafetyManager: SessionSafetyManager,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            require(modelClass.isAssignableFrom(MediaLibraryViewModel::class.java))
            return MediaLibraryViewModel(
                permissionManager,
                repository,
                preferencesStore,
                operationCoordinator,
                sessionSafetyManager,
            ) as T
        }
    }

    private companion object { const val TAG = "MediaLibraryViewModel" }

    private suspend fun executeValidatedOperation(operation: com.linz.smartgallery.operations.ValidatedMediaOperation) {
        mutableOperationState.value = MediaOperationUiState.Running(operation.type, operation.subjects.size)
        handleExecutionStep(operationCoordinator.begin(operation))
    }

    private suspend fun handleExecutionStep(step: OperationExecutionStep) {
        when (step) {
            is OperationExecutionStep.NeedsAndroidConsent -> {
                mutableOperationState.value = MediaOperationUiState.AwaitingAndroid(
                    step.type,
                    step.batchNumber,
                    step.batchCount,
                    step.itemCount,
                )
                mutableAndroidConsentRequests.emit(step.pendingIntent)
            }
            is OperationExecutionStep.Finished -> {
                mutableOperationState.value = MediaOperationUiState.Completed(step.result)
                val status = permissionManager.currentStatus()
                if (status.hasAnyAccess) synchronizeKeepingContent(status)
            }
            is OperationExecutionStep.Rejected -> mutableOperationState.value = MediaOperationUiState.Rejected(step.failures)
        }
    }

    private suspend fun requestRestoreSubjects(result: BatchOperationResult) {
        mutableOperationState.value = MediaOperationUiState.Validating(MediaOperationType.RESTORE_FROM_TRASH, result.successCount)
        val request = MediaOperationRequest(
            MediaOperationType.RESTORE_FROM_TRASH,
            result.items.filter { it.succeeded }.mapNotNull(OperationItemResult::resultingSubject),
        )
        when (val validation = operationCoordinator.validate(request)) {
            is OperationValidationResult.Valid -> executeValidatedOperation(validation.operation)
            is OperationValidationResult.Invalid -> mutableOperationState.value = MediaOperationUiState.Rejected(validation.failures)
        }
    }
}
