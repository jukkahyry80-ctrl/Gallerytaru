package com.example.util

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.text.format.Formatter
import android.widget.Toast
import com.example.R
import com.example.data.DevicePhoto
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object ShareHelper {

    fun sharePhotos(context: Context, photos: List<DevicePhoto>) {
        if (photos.isEmpty()) return

        if (photos.size == 1) {
            shareSinglePhoto(context, photos.first())
        } else {
            shareMultiplePhotos(context, photos)
        }
    }

    private fun shareSinglePhoto(context: Context, photo: DevicePhoto) {
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = photo.mimeType.ifBlank { "image/*" }
            putExtra(Intent.EXTRA_STREAM, photo.contentUri)
            clipData = ClipData.newRawUri(photo.displayName, photo.contentUri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        launchChooser(
            context = context,
            intent = sendIntent,
            title = context.getString(R.string.share_chooser_title)
        )
    }

    private fun shareMultiplePhotos(context: Context, photos: List<DevicePhoto>) {
        val uris = ArrayList(photos.map { it.contentUri })
        val clipData = ClipData.newRawUri(photos.first().displayName, photos.first().contentUri).apply {
            for (i in 1 until photos.size) {
                addItem(ClipData.Item(photos[i].contentUri))
            }
        }
        val sendIntent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = "image/*"
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
            this.clipData = clipData
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        launchChooser(
            context = context,
            intent = sendIntent,
            title = context.getString(R.string.share_multiple_chooser_title, photos.size)
        )
    }

    private fun launchChooser(context: Context, intent: Intent, title: String) {
        runCatching {
            val chooser = Intent.createChooser(intent, title).apply {
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(chooser)
        }.onFailure {
            Toast.makeText(
                context,
                context.getString(R.string.share_error_message),
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    fun formatPhotoDate(seconds: Long): String {
        if (seconds <= 0L) return ""
        val formatter = SimpleDateFormat("MMM d, yyyy", Locale.getDefault())
        return formatter.format(Date(seconds * 1000L))
    }

    fun formatPhotoDateTime(seconds: Long): String {
        if (seconds <= 0L) return ""
        val formatter = SimpleDateFormat("MMM d, yyyy • h:mm a", Locale.getDefault())
        return formatter.format(Date(seconds * 1000L))
    }

    fun formatFileSize(context: Context, bytes: Long): String {
        if (bytes <= 0L) return ""
        return Formatter.formatShortFileSize(context, bytes)
    }
}
