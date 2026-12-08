package com.example.data

import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.database.ContentObserver
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.provider.MediaStore
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext

interface PhotoRepository {
    suspend fun loadDevicePhotos(): List<DevicePhoto>
    fun observeDevicePhotos(): Flow<List<DevicePhoto>>
    suspend fun resolvePickedUris(uris: List<Uri>): List<DevicePhoto>
}

class MediaStorePhotoRepository(
    private val context: Context
) : PhotoRepository {

    private val contentResolver: ContentResolver
        get() = context.contentResolver

    override suspend fun loadDevicePhotos(): List<DevicePhoto> = withContext(Dispatchers.IO) {
        queryAllMedia()
    }

    override fun observeDevicePhotos(): Flow<List<DevicePhoto>> = callbackFlow {
        val observerThread = HandlerThread("GalleryMediaObserver").apply { start() }
        val backgroundHandler = Handler(observerThread.looper)

        val refreshRunnable = Runnable {
            trySend(queryAllMedia())
        }

        // Initial load on the IO/callbackFlow thread
        trySend(queryAllMedia())

        val observer = object : ContentObserver(backgroundHandler) {
            override fun onChange(selfChange: Boolean) {
                backgroundHandler.removeCallbacks(refreshRunnable)
                backgroundHandler.postDelayed(refreshRunnable, 300L)
            }
        }

        contentResolver.registerContentObserver(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            true,
            observer
        )
        contentResolver.registerContentObserver(
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
            true,
            observer
        )

        awaitClose {
            backgroundHandler.removeCallbacks(refreshRunnable)
            contentResolver.unregisterContentObserver(observer)
            observerThread.quitSafely()
        }
    }.flowOn(Dispatchers.IO)

    override suspend fun resolvePickedUris(uris: List<Uri>): List<DevicePhoto> = withContext(Dispatchers.IO) {
        uris.mapIndexed { index, uri ->
            var displayName = "Tiedosto ${index + 1}"
            var sizeBytes = 0L
            var dateTakenSeconds = 0L
            var dateModifiedSeconds = System.currentTimeMillis() / 1000L
            runCatching {
                contentResolver.query(
                    uri,
                    arrayOf(
                        OpenableColumns.DISPLAY_NAME,
                        OpenableColumns.SIZE,
                        MediaStore.MediaColumns.DATE_TAKEN,
                        MediaStore.MediaColumns.DATE_MODIFIED
                    ),
                    null,
                    null,
                    null
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                        val takenIdx = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_TAKEN)
                        val modifiedIdx = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_MODIFIED)
                        if (nameIdx >= 0) {
                            displayName = cursor.getString(nameIdx) ?: displayName
                        }
                        if (sizeIdx >= 0) {
                            sizeBytes = cursor.getLong(sizeIdx)
                        }
                        if (takenIdx >= 0 && !cursor.isNull(takenIdx)) {
                            val takenMs = cursor.getLong(takenIdx)
                            if (takenMs > 0L) {
                                dateTakenSeconds = takenMs / 1000L
                            }
                        }
                        if (modifiedIdx >= 0 && !cursor.isNull(modifiedIdx)) {
                            val modSec = cursor.getLong(modifiedIdx)
                            if (modSec > 0L) {
                                dateModifiedSeconds = modSec
                            }
                        }
                    }
                }
            }
            val mimeType = contentResolver.getType(uri) ?: "image/*"
            val isVideo = mimeType.startsWith("video/")
            var durationMs = 0L
            if (isVideo) {
                runCatching {
                    MediaMetadataRetriever().use { retriever ->
                        retriever.setDataSource(context, uri)
                        durationMs = retriever.extractMetadata(
                            MediaMetadataRetriever.METADATA_KEY_DURATION
                        )?.toLongOrNull() ?: 0L
                    }
                }
            }
            DevicePhoto(
                id = uri.toString().hashCode().toLong(),
                contentUri = uri,
                displayName = displayName,
                dateModifiedSeconds = dateModifiedSeconds,
                width = 0,
                height = 0,
                sizeBytes = sizeBytes,
                mimeType = mimeType,
                bucketName = "",
                mediaType = if (isVideo) MediaType.VIDEO else MediaType.PHOTO,
                durationMs = durationMs,
                dateTakenSeconds = dateTakenSeconds
            )
        }
    }

    private fun queryAllMedia(): List<DevicePhoto> {
        val images = queryAllImages()
        val videos = queryAllVideos()
        return GalleryDateGrouper.sortPhotosByDateDescending(images + videos)
    }

    private fun queryAllImages(): List<DevicePhoto> {
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        }

        val projection = buildList {
            add(MediaStore.Images.Media._ID)
            add(MediaStore.Images.Media.DISPLAY_NAME)
            add(MediaStore.Images.Media.DATE_MODIFIED)
            add(MediaStore.Images.Media.DATE_TAKEN)
            add(MediaStore.Images.Media.WIDTH)
            add(MediaStore.Images.Media.HEIGHT)
            add(MediaStore.Images.Media.SIZE)
            add(MediaStore.Images.Media.MIME_TYPE)
            add(MediaStore.Images.Media.ORIENTATION)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.Images.Media.BUCKET_DISPLAY_NAME)
            }
        }.toTypedArray()

        val sortOrder = "${MediaStore.Images.Media.DATE_MODIFIED} DESC, ${MediaStore.Images.Media._ID} DESC"
        val photos = mutableListOf<DevicePhoto>()

        runCatching {
            contentResolver.query(
                collection,
                projection,
                null,
                null,
                sortOrder
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
                val nameCol = cursor.getColumnIndex(MediaStore.Images.Media.DISPLAY_NAME)
                val dateCol = cursor.getColumnIndex(MediaStore.Images.Media.DATE_MODIFIED)
                val dateTakenCol = cursor.getColumnIndex(MediaStore.Images.Media.DATE_TAKEN)
                val widthCol = cursor.getColumnIndex(MediaStore.Images.Media.WIDTH)
                val heightCol = cursor.getColumnIndex(MediaStore.Images.Media.HEIGHT)
                val sizeCol = cursor.getColumnIndex(MediaStore.Images.Media.SIZE)
                val mimeCol = cursor.getColumnIndex(MediaStore.Images.Media.MIME_TYPE)
                val orientationCol = cursor.getColumnIndex(MediaStore.Images.Media.ORIENTATION)
                val bucketCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Images.Media.BUCKET_DISPLAY_NAME)
                } else {
                    -1
                }

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val contentUri = ContentUris.withAppendedId(
                        MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                        id
                    )
                    val rawWidth = if (widthCol >= 0) cursor.getInt(widthCol) else 0
                    val rawHeight = if (heightCol >= 0) cursor.getInt(heightCol) else 0
                    val orientation = if (orientationCol >= 0) cursor.getInt(orientationCol) else 0
                    val isRotated = orientation == 90 || orientation == 270
                    val width = if (isRotated) rawHeight else rawWidth
                    val height = if (isRotated) rawWidth else rawHeight
                    val dateTakenMs = if (dateTakenCol >= 0 && !cursor.isNull(dateTakenCol)) {
                        cursor.getLong(dateTakenCol)
                    } else {
                        0L
                    }

                    photos.add(
                        DevicePhoto(
                            id = id,
                            contentUri = contentUri,
                            displayName = if (nameCol >= 0) cursor.getString(nameCol) ?: "Kuva" else "Kuva",
                            dateModifiedSeconds = if (dateCol >= 0) cursor.getLong(dateCol) else 0L,
                            width = width,
                            height = height,
                            sizeBytes = if (sizeCol >= 0) cursor.getLong(sizeCol) else 0L,
                            mimeType = if (mimeCol >= 0) cursor.getString(mimeCol) ?: "image/*" else "image/*",
                            bucketName = if (bucketCol >= 0) cursor.getString(bucketCol) ?: "" else "",
                            mediaType = MediaType.PHOTO,
                            durationMs = 0L,
                            dateTakenSeconds = if (dateTakenMs > 0L) dateTakenMs / 1000L else 0L
                        )
                    )
                }
            }
        }

        return photos
    }

    private fun queryAllVideos(): List<DevicePhoto> {
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        }

        val projection = buildList {
            add(MediaStore.Video.Media._ID)
            add(MediaStore.Video.Media.DISPLAY_NAME)
            add(MediaStore.Video.Media.DATE_MODIFIED)
            add(MediaStore.Video.Media.DATE_TAKEN)
            add(MediaStore.Video.Media.WIDTH)
            add(MediaStore.Video.Media.HEIGHT)
            add(MediaStore.Video.Media.SIZE)
            add(MediaStore.Video.Media.MIME_TYPE)
            add(MediaStore.Video.Media.DURATION)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
                add(MediaStore.Video.Media.ORIENTATION)
            }
        }.toTypedArray()

        val sortOrder = "${MediaStore.Video.Media.DATE_MODIFIED} DESC, ${MediaStore.Video.Media._ID} DESC"
        val videos = mutableListOf<DevicePhoto>()

        runCatching {
            contentResolver.query(
                collection,
                projection,
                null,
                null,
                sortOrder
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                val nameCol = cursor.getColumnIndex(MediaStore.Video.Media.DISPLAY_NAME)
                val dateCol = cursor.getColumnIndex(MediaStore.Video.Media.DATE_MODIFIED)
                val dateTakenCol = cursor.getColumnIndex(MediaStore.Video.Media.DATE_TAKEN)
                val widthCol = cursor.getColumnIndex(MediaStore.Video.Media.WIDTH)
                val heightCol = cursor.getColumnIndex(MediaStore.Video.Media.HEIGHT)
                val sizeCol = cursor.getColumnIndex(MediaStore.Video.Media.SIZE)
                val mimeCol = cursor.getColumnIndex(MediaStore.Video.Media.MIME_TYPE)
                val durationCol = cursor.getColumnIndex(MediaStore.Video.Media.DURATION)
                val bucketCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
                } else {
                    -1
                }
                val orientationCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Video.Media.ORIENTATION)
                } else {
                    -1
                }

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val contentUri = ContentUris.withAppendedId(
                        MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                        id
                    )
                    val rawWidth = if (widthCol >= 0) cursor.getInt(widthCol) else 0
                    val rawHeight = if (heightCol >= 0) cursor.getInt(heightCol) else 0
                    val orientation = if (orientationCol >= 0) cursor.getInt(orientationCol) else 0
                    val isRotated = orientation == 90 || orientation == 270
                    val width = if (isRotated) rawHeight else rawWidth
                    val height = if (isRotated) rawWidth else rawHeight
                    val dateTakenMs = if (dateTakenCol >= 0 && !cursor.isNull(dateTakenCol)) {
                        cursor.getLong(dateTakenCol)
                    } else {
                        0L
                    }

                    videos.add(
                        DevicePhoto(
                            id = id,
                            contentUri = contentUri,
                            displayName = if (nameCol >= 0) cursor.getString(nameCol) ?: "Video" else "Video",
                            dateModifiedSeconds = if (dateCol >= 0) cursor.getLong(dateCol) else 0L,
                            width = width,
                            height = height,
                            sizeBytes = if (sizeCol >= 0) cursor.getLong(sizeCol) else 0L,
                            mimeType = if (mimeCol >= 0) cursor.getString(mimeCol) ?: "video/*" else "video/*",
                            bucketName = if (bucketCol >= 0) cursor.getString(bucketCol) ?: "" else "",
                            mediaType = MediaType.VIDEO,
                            durationMs = if (durationCol >= 0) cursor.getLong(durationCol) else 0L,
                            dateTakenSeconds = if (dateTakenMs > 0L) dateTakenMs / 1000L else 0L
                        )
                    )
                }
            }
        }

        return videos
    }
}
