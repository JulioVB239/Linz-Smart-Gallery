package com.linz.smartgallery.ui.library

import com.linz.smartgallery.domain.model.MediaLibrarySnapshot
import com.linz.smartgallery.media.permission.MediaPermissionStatus

sealed interface MediaLibraryUiState {
    data object Unknown : MediaLibraryUiState
    data object PermissionRequired : MediaLibraryUiState
    data object RequestingPermission : MediaLibraryUiState

    data class PermissionDenied(
        val openSettingsSuggested: Boolean,
    ) : MediaLibraryUiState

    data class Loading(
        val permissionStatus: MediaPermissionStatus,
    ) : MediaLibraryUiState

    data class Success(
        val permissionStatus: MediaPermissionStatus,
        val snapshot: MediaLibrarySnapshot,
        val isSyncing: Boolean = false,
    ) : MediaLibraryUiState

    data class Empty(
        val permissionStatus: MediaPermissionStatus,
        val snapshot: MediaLibrarySnapshot,
        val isSyncing: Boolean = false,
    ) : MediaLibraryUiState

    data class Error(
        val permissionStatus: MediaPermissionStatus?,
        val message: String,
    ) : MediaLibraryUiState
}
