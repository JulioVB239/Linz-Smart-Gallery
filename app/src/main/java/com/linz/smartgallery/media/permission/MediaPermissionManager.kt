package com.linz.smartgallery.media.permission

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

enum class MediaAccessLevel {
    FULL,
    PARTIAL,
    DENIED,
}

data class MediaPermissionStatus(
    val level: MediaAccessLevel,
    val canReadImages: Boolean,
    val canReadVideos: Boolean,
    val selectedMediaOnly: Boolean = false,
) {
    val hasAnyAccess: Boolean
        get() = canReadImages || canReadVideos
}

class MediaPermissionManager(
    private val context: Context,
) {
    fun permissionsToRequest(): Array<String> = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> arrayOf(
            Manifest.permission.READ_MEDIA_IMAGES,
            Manifest.permission.READ_MEDIA_VIDEO,
            Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED,
        )

        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> arrayOf(
            Manifest.permission.READ_MEDIA_IMAGES,
            Manifest.permission.READ_MEDIA_VIDEO,
        )

        else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
    }

    fun currentStatus(): MediaPermissionStatus {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            val granted = isGranted(Manifest.permission.READ_EXTERNAL_STORAGE)
            return MediaPermissionStatus(
                level = if (granted) MediaAccessLevel.FULL else MediaAccessLevel.DENIED,
                canReadImages = granted,
                canReadVideos = granted,
            )
        }

        val imagesGranted = isGranted(Manifest.permission.READ_MEDIA_IMAGES)
        val videosGranted = isGranted(Manifest.permission.READ_MEDIA_VIDEO)
        val selectedMediaGranted =
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
                isGranted(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)

        return when {
            imagesGranted && videosGranted -> MediaPermissionStatus(
                level = MediaAccessLevel.FULL,
                canReadImages = true,
                canReadVideos = true,
            )

            selectedMediaGranted -> MediaPermissionStatus(
                level = MediaAccessLevel.PARTIAL,
                canReadImages = true,
                canReadVideos = true,
                selectedMediaOnly = true,
            )

            imagesGranted || videosGranted -> MediaPermissionStatus(
                level = MediaAccessLevel.PARTIAL,
                canReadImages = imagesGranted,
                canReadVideos = videosGranted,
            )

            else -> MediaPermissionStatus(
                level = MediaAccessLevel.DENIED,
                canReadImages = false,
                canReadVideos = false,
            )
        }
    }

    fun shouldShowAnyRationale(activity: Activity): Boolean =
        permissionsToRequest().any { permission ->
            ActivityCompat.shouldShowRequestPermissionRationale(activity, permission)
        }

    private fun isGranted(permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
}
