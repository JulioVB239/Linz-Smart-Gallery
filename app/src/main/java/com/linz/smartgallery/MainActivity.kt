package com.linz.smartgallery

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import com.linz.smartgallery.data.mediastore.MediaStoreDataSource
import com.linz.smartgallery.data.repository.MediaRepository
import com.linz.smartgallery.media.permission.MediaPermissionManager
import com.linz.smartgallery.ui.LinzSmartGalleryApp
import com.linz.smartgallery.ui.library.MediaLibraryViewModel
import com.linz.smartgallery.ui.theme.LinzSmartGalleryTheme

class MainActivity : ComponentActivity() {
    private val permissionManager by lazy {
        MediaPermissionManager(applicationContext)
    }

    private val mediaLibraryViewModel: MediaLibraryViewModel by viewModels {
        MediaLibraryViewModel.Factory(
            permissionManager = permissionManager,
            repository = MediaRepository(
                dataSource = MediaStoreDataSource(contentResolver),
            ),
        )
    }

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        mediaLibraryViewModel.onPermissionRequestCompleted(this)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            LinzSmartGalleryTheme {
                LinzSmartGalleryApp(
                    viewModel = mediaLibraryViewModel,
                    onRequestPermissions = {
                        mediaLibraryViewModel.onPermissionRequestStarted()
                        permissionLauncher.launch(mediaLibraryViewModel.permissionsToRequest())
                    },
                    onOpenAppSettings = ::openAppSettings,
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        mediaLibraryViewModel.refreshPermissionAndLibrary()
    }

    private fun openAppSettings() {
        startActivity(
            Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", packageName, null),
            ),
        )
    }
}

