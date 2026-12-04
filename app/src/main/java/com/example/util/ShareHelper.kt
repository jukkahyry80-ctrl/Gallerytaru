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

    fun sharePhotos(context: Context, photos: List<DevicePhoto>): Boolean {
        val chooser = buildShareChooserIntent(context, photos) ?: return false
        return launchChooser(context, chooser)
    }

    fun buildShareChooserIntent(context: Context, photos: List<DevicePhoto>): Intent? {
        if (photos.isEmpty()) return null

        val (targetIntent, title) = if (photos.size == 1) {
            val media = photos.first()
            val defaultMime = if (media.isVideo) "video/*" else "image/*"
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = media.mimeType.ifBlank { defaultMime }
                putExtra(Intent.EXTRA_STREAM, media.contentUri)
                clipData = ClipData.newRawUri(media.displayName, media.contentUri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            sendIntent to context.getString(R.string.share_chooser_title)
        } else {
            val uris = ArrayList(photos.map { it.contentUri })
            val clipData = ClipData.newRawUri(photos.first().displayName, photos.first().contentUri).apply {
                for (i in 1 until photos.size) {
                    addItem(ClipData.Item(photos[i].contentUri))
                }
            }
            val hasImages = photos.any { !it.isVideo }
            val hasVideos = photos.any { it.isVideo }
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
            sendIntent to context.getString(R.string.share_multiple_chooser_title, photos.size)
        }

        return Intent.createChooser(targetIntent, title).apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    private fun launchChooser(context: Context, chooser: Intent): Boolean {
        return runCatching {
            context.startActivity(chooser)
            true
        }.onFailure {
            Toast.makeText(
                context,
                context.getString(R.string.share_error_message),
                Toast.LENGTH_SHORT
            ).show()
        }.getOrDefault(false)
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
