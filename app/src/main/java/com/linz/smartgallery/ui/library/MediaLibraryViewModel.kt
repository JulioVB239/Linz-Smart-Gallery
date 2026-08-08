package com.linz.smartgallery.ui.library

import android.app.Activity
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.linz.smartgallery.data.repository.MediaRepository
import com.linz.smartgallery.domain.model.MediaLibrarySnapshot
import com.linz.smartgallery.media.permission.MediaAccessLevel
import com.linz.smartgallery.media.permission.MediaPermissionManager
import com.linz.smartgallery.media.permission.MediaPermissionStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.launch

@OptIn(FlowPreview::class)
class MediaLibraryViewModel(
    private val permissionManager: MediaPermissionManager,
    private val repository: MediaRepository,
) : ViewModel() {
    private val mutableUiState = MutableStateFlow<MediaLibraryUiState>(MediaLibraryUiState.Unknown)
    val uiState: StateFlow<MediaLibraryUiState> = mutableUiState.asStateFlow()

    private var permissionRequestCount = 0
    private var syncJob: Job? = null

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

    private fun publish(
        permissionStatus: MediaPermissionStatus,
        snapshot: MediaLibrarySnapshot,
        isSyncing: Boolean,
    ) {
        mutableUiState.value = if (snapshot.stats.totalCount == 0L) {
            MediaLibraryUiState.Empty(permissionStatus, snapshot, isSyncing)
        } else {
            MediaLibraryUiState.Success(permissionStatus, snapshot, isSyncing)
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
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            require(modelClass.isAssignableFrom(MediaLibraryViewModel::class.java))
            return MediaLibraryViewModel(permissionManager, repository) as T
        }
    }

    private companion object { const val TAG = "MediaLibraryViewModel" }
}
