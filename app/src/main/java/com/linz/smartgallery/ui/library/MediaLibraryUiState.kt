package com.linz.smartgallery.ui.library

import com.linz.smartgallery.domain.model.MediaLibrarySnapshot
import com.linz.smartgallery.domain.gallery.GroupingMode
import com.linz.smartgallery.domain.gallery.SortingMode
import com.linz.smartgallery.domain.gallery.OrganizedGallery
import com.linz.smartgallery.domain.presentation.AlbumSummary
import com.linz.smartgallery.domain.presentation.AlbumSortMode
import com.linz.smartgallery.domain.presentation.GalleryQuery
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
        val organization: OrganizedGallery,
        val groupingMode: GroupingMode,
        val sortingMode: SortingMode,
        val query: GalleryQuery,
        val albums: List<AlbumSummary>,
        val mediaGridColumns: Int,
        val albumGridColumns: Int,
        val albumSortMode: AlbumSortMode,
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
