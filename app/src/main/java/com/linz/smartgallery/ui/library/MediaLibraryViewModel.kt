package com.linz.smartgallery.ui.library

import android.app.Activity
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.linz.smartgallery.data.repository.MediaRepository
import com.linz.smartgallery.media.permission.MediaAccessLevel
import com.linz.smartgallery.media.permission.MediaPermissionManager
import com.linz.smartgallery.media.permission.MediaPermissionStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class MediaLibraryViewModel(
    private val permissionManager: MediaPermissionManager,
    private val repository: MediaRepository,
) : ViewModel() {
    private val mutableUiState = MutableStateFlow<MediaLibraryUiState>(MediaLibraryUiState.Unknown)
    val uiState: StateFlow<MediaLibraryUiState> = mutableUiState.asStateFlow()

    private var permissionRequestCount = 0
    private var scanJob: Job? = null

    fun permissionsToRequest(): Array<String> = permissionManager.permissionsToRequest()

    fun onPermissionRequestStarted() {
        permissionRequestCount++
        scanJob?.cancel()
        mutableUiState.value = MediaLibraryUiState.RequestingPermission
    }

    fun onPermissionRequestCompleted(activity: Activity) {
        val permissionStatus = permissionManager.currentStatus()
        if (permissionStatus.hasAnyAccess) {
            scan(permissionStatus)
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
            val loadedPermissionStatus = when (val state = mutableUiState.value) {
                is MediaLibraryUiState.Success -> state.permissionStatus
                is MediaLibraryUiState.Empty -> state.permissionStatus
                else -> null
            }
            if (loadedPermissionStatus == permissionStatus) return
            scan(permissionStatus)
        } else if (permissionRequestCount == 0) {
            mutableUiState.value = MediaLibraryUiState.PermissionRequired
        } else {
            mutableUiState.value = MediaLibraryUiState.PermissionDenied(
                openSettingsSuggested = permissionRequestCount >= 2,
            )
        }
    }

    fun refreshLibrary() {
        val permissionStatus = permissionManager.currentStatus()
        if (permissionStatus.hasAnyAccess) {
            scan(permissionStatus)
        } else {
            mutableUiState.value = MediaLibraryUiState.PermissionDenied(
                openSettingsSuggested = permissionRequestCount >= 2,
            )
        }
    }

    private fun scan(permissionStatus: MediaPermissionStatus) {
        if (scanJob?.isActive == true &&
            (mutableUiState.value as? MediaLibraryUiState.Loading)?.permissionStatus == permissionStatus
        ) {
            return
        }
        scanJob?.cancel()
        scanJob = viewModelScope.launch {
            mutableUiState.value = MediaLibraryUiState.Loading(permissionStatus)
            try {
                val snapshot = repository.scanLibrary(
                    readImages = permissionStatus.canReadImages,
                    readVideos = permissionStatus.canReadVideos,
                )
                mutableUiState.value = if (snapshot.stats.totalCount == 0L) {
                    MediaLibraryUiState.Empty(permissionStatus, snapshot)
                } else {
                    MediaLibraryUiState.Success(permissionStatus, snapshot)
                }
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: SecurityException) {
                Log.w(TAG, "MediaStore permission changed during scan", exception)
                val latestPermission = permissionManager.currentStatus()
                mutableUiState.value = if (latestPermission.level == MediaAccessLevel.DENIED) {
                    MediaLibraryUiState.PermissionDenied(
                        openSettingsSuggested = permissionRequestCount >= 2,
                    )
                } else {
                    MediaLibraryUiState.Error(
                        permissionStatus = latestPermission,
                        message = "O acesso à biblioteca mudou durante a consulta.",
                    )
                }
            } catch (exception: Exception) {
                Log.e(TAG, "MediaStore scan failed", exception)
                mutableUiState.value = MediaLibraryUiState.Error(
                    permissionStatus = permissionStatus,
                    message = "Não foi possível analisar a biblioteca.",
                )
            }
        }
    }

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

    private companion object {
        const val TAG = "MediaLibraryViewModel"
    }
}
