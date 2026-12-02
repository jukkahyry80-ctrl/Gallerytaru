package com.example.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.runtime.Immutable
import androidx.core.content.ContextCompat
import com.example.data.DevicePhoto
import com.example.data.PreviewMode

enum class GalleryPermissionState {
    FULL_ACCESS,
    PARTIAL_ACCESS,
    DENIED
}

@Immutable
data class GalleryUiState(
    val isLoading: Boolean = true,
    val permissionState: GalleryPermissionState = GalleryPermissionState.DENIED,
    val devicePhotos: List<DevicePhoto> = emptyList(),
    val pickedPhotos: List<DevicePhoto> = emptyList(),
    val selectedMode: PreviewMode = PreviewMode.GRID,
    val isSelectionMode: Boolean = false,
    val selectedPhotoIds: Set<Long> = emptySet(),
    val activeFilmstripIndex: Int = 0,
    val viewerPhotoIndex: Int? = null,
    val showPhotoDetailsSheet: Boolean = false
) {
    val displayedPhotos: List<DevicePhoto>
        get() = if (devicePhotos.isNotEmpty()) devicePhotos else pickedPhotos

    val selectedPhotos: List<DevicePhoto>
        get() = displayedPhotos.filter { it.id in selectedPhotoIds }
}

object GalleryPermissions {

    fun requiredPermissions(): Array<String> = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> arrayOf(
            Manifest.permission.READ_MEDIA_IMAGES,
            Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
        )
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> arrayOf(
            Manifest.permission.READ_MEDIA_IMAGES
        )
        else -> arrayOf(
            Manifest.permission.READ_EXTERNAL_STORAGE
        )
    }

    fun evaluatePermissionState(context: Context): GalleryPermissionState {
        return when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> {
                val fullGranted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.READ_MEDIA_IMAGES
                ) == PackageManager.PERMISSION_GRANTED
                val partialGranted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
                ) == PackageManager.PERMISSION_GRANTED

                when {
                    fullGranted -> GalleryPermissionState.FULL_ACCESS
                    partialGranted -> GalleryPermissionState.PARTIAL_ACCESS
                    else -> GalleryPermissionState.DENIED
                }
            }
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> {
                val granted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.READ_MEDIA_IMAGES
                ) == PackageManager.PERMISSION_GRANTED
                if (granted) GalleryPermissionState.FULL_ACCESS else GalleryPermissionState.DENIED
            }
            else -> {
                val granted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.READ_EXTERNAL_STORAGE
                ) == PackageManager.PERMISSION_GRANTED
                if (granted) GalleryPermissionState.FULL_ACCESS else GalleryPermissionState.DENIED
            }
        }
    }
}
