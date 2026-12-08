package com.example.data

import android.net.Uri
import androidx.compose.runtime.Immutable

enum class MediaType {
    PHOTO,
    VIDEO
}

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
    val bucketName: String,
    val mediaType: MediaType = MediaType.PHOTO,
    val durationMs: Long = 0L,
    val dateTakenSeconds: Long = 0L
) {
    val displayDateSeconds: Long
        get() = if (dateTakenSeconds > 0L) dateTakenSeconds else dateModifiedSeconds

    val isVideo: Boolean
        get() = mediaType == MediaType.VIDEO

    val isGif: Boolean
        get() = !isVideo && (
            mimeType.equals("image/gif", ignoreCase = true) ||
                displayName.endsWith(".gif", ignoreCase = true)
            )

    val uniqueKey: String
        get() = "${mediaType.name}_$id"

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
