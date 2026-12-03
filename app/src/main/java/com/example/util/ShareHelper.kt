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
import java.util.concurrent.TimeUnit

object ShareHelper {

    fun sharePhotos(context: Context, photos: List<DevicePhoto>) {
        if (photos.isEmpty()) return

        if (photos.size == 1) {
            shareSingleMedia(context, photos.first())
        } else {
            shareMultipleMedia(context, photos)
        }
    }

    private fun shareSingleMedia(context: Context, media: DevicePhoto) {
        val defaultMime = if (media.isVideo) "video/*" else "image/*"
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = media.mimeType.ifBlank { defaultMime }
            putExtra(Intent.EXTRA_STREAM, media.contentUri)
            clipData = ClipData.newRawUri(media.displayName, media.contentUri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        launchChooser(
            context = context,
            intent = sendIntent,
            title = context.getString(R.string.share_chooser_title)
        )
    }

    private fun shareMultipleMedia(context: Context, items: List<DevicePhoto>) {
        val uris = ArrayList(items.map { it.contentUri })
        val clipData = ClipData.newRawUri(items.first().displayName, items.first().contentUri).apply {
            for (i in 1 until items.size) {
                addItem(ClipData.Item(items[i].contentUri))
            }
        }
        val hasImages = items.any { !it.isVideo }
        val hasVideos = items.any { it.isVideo }
        val mimeType = when {
            hasImages && hasVideos -> "*/*"
            hasVideos -> "video/*"
            else -> "image/*"
        }

        val sendIntent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = mimeType
            if (hasImages && hasVideos) {
                putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("image/*", "video/*"))
            }
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
            this.clipData = clipData
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        launchChooser(
            context = context,
            intent = sendIntent,
            title = context.getString(R.string.share_multiple_chooser_title, items.size)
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

    private val dateFormatter = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue(): SimpleDateFormat {
            return SimpleDateFormat("d.M.yyyy", Locale.getDefault())
        }
    }

    private val dateTimeFormatter = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue(): SimpleDateFormat {
            return SimpleDateFormat("d.M.yyyy • HH:mm", Locale.getDefault())
        }
    }

    fun formatPhotoDate(seconds: Long): String {
        if (seconds <= 0L) return ""
        return dateFormatter.get()?.format(Date(seconds * 1000L)) ?: ""
    }

    fun formatPhotoDateTime(seconds: Long): String {
        if (seconds <= 0L) return ""
        return dateTimeFormatter.get()?.format(Date(seconds * 1000L)) ?: ""
    }

    fun formatDuration(durationMs: Long): String {
        if (durationMs <= 0L) return ""
        val totalSeconds = TimeUnit.MILLISECONDS.toSeconds(durationMs)
        val hours = totalSeconds / 3600
        val minutes = (totalSeconds % 3600) / 60
        val seconds = totalSeconds % 60
        return if (hours > 0) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%d:%02d", minutes, seconds)
        }
    }

    fun formatFileSize(context: Context, bytes: Long): String {
        if (bytes <= 0L) return ""
        return Formatter.formatShortFileSize(context, bytes)
    }
}
