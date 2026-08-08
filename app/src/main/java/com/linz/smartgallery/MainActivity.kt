package com.linz.smartgallery

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import com.linz.smartgallery.data.mediastore.MediaStoreDataSource
import com.linz.smartgallery.data.local.LocalMediaDataSource
import com.linz.smartgallery.data.repository.MediaRepository
import com.linz.smartgallery.media.permission.MediaPermissionManager
import com.linz.smartgallery.ui.LinzSmartGalleryApp
import com.linz.smartgallery.ui.gallery.GalleryBenchmarkTracker
import com.linz.smartgallery.ui.library.MediaLibraryViewModel
import com.linz.smartgallery.ui.theme.LinzSmartGalleryTheme

class MainActivity : ComponentActivity() {
    private val thumbnailBackend by lazy {
        ThumbnailBackend.fromBenchmarkExtra(intent.getStringExtra(EXTRA_THUMBNAIL_BACKEND))
    }
    private val thumbnailLoader by lazy {
        (application as LinzApplication).thumbnailLoader(thumbnailBackend)
    }
    private val benchmarkTracker by lazy {
        GalleryBenchmarkTracker(onInitialViewportReady = ::reportFullyDrawn)
    }
    private val permissionManager by lazy {
        MediaPermissionManager(applicationContext)
    }

    private val mediaLibraryViewModel: MediaLibraryViewModel by viewModels {
        MediaLibraryViewModel.Factory(
            permissionManager = permissionManager,
            repository = MediaRepository(
                dataSource = MediaStoreDataSource(contentResolver),
                localDataSource = LocalMediaDataSource(
                    (application as LinzApplication).mediaDatabase,
                ),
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
        Log.i(TAG, "Thumbnail backend: $thumbnailBackend")
        enableEdgeToEdge()
        setContent {
            LinzSmartGalleryTheme {
                LinzSmartGalleryApp(
                    viewModel = mediaLibraryViewModel,
                    thumbnailLoader = thumbnailLoader,
                    benchmarkTracker = benchmarkTracker,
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

    private companion object {
        const val TAG = "MainActivity"
        const val EXTRA_THUMBNAIL_BACKEND = "thumbnail_backend"
    }
}
