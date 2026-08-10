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
import androidx.activity.result.IntentSenderRequest
import androidx.activity.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.linz.smartgallery.media.permission.MediaPermissionManager
import com.linz.smartgallery.data.preferences.GalleryPreferencesStore
import com.linz.smartgallery.ui.LinzSmartGalleryApp
import com.linz.smartgallery.ui.gallery.GalleryBenchmarkTracker
import com.linz.smartgallery.ui.library.MediaLibraryViewModel
import com.linz.smartgallery.ui.theme.LinzSmartGalleryTheme
import kotlinx.coroutines.launch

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
            repository = (application as LinzApplication).mediaRepository,
            preferencesStore = GalleryPreferencesStore(applicationContext),
            operationCoordinator = (application as LinzApplication).mediaOperationCoordinator,
            sessionSafetyManager = (application as LinzApplication).sessionSafetyManager,
        )
    }

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        mediaLibraryViewModel.onPermissionRequestCompleted(this)
    }

    private val mediaConsentLauncher = registerForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult(),
    ) { result ->
        mediaLibraryViewModel.onAndroidConsentResult(result.resultCode == RESULT_OK)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Log.i(TAG, "Thumbnail backend: $thumbnailBackend")
        enableEdgeToEdge()
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                mediaLibraryViewModel.androidConsentRequests.collect { pendingIntent ->
                    mediaConsentLauncher.launch(IntentSenderRequest.Builder(pendingIntent.intentSender).build())
                }
            }
        }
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
