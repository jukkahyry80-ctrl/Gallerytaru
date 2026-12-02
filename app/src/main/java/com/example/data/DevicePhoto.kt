package com.example.data

import android.net.Uri
import androidx.compose.runtime.Immutable

@Immutable
data class DevicePhoto(
    val id: Long,
    val contentUri: Uri,
    val displayName: String,
    val dateModifiedSeconds: Long,
    val width: Int,
    val height: Int,
    val sizeBytes: Long,
    val mimeType: String,
    val bucketName: String
) {
    val aspectRatio: Float
        get() = if (width > 0 && height > 0) {
            (width.toFloat() / height.toFloat()).coerceIn(0.45f, 2.2f)
        } else {
            1f
        }
}

enum class PreviewMode {
    GRID,
    MOSAIC,
    CARDS,
    FILMSTRIP
}
