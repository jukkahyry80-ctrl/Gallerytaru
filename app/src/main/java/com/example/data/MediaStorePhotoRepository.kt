package com.example.data

import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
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
        queryAllImages()
    }

    override fun observeDevicePhotos(): Flow<List<DevicePhoto>> = callbackFlow {
        trySend(queryAllImages())

        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                trySend(queryAllImages())
            }
        }

        contentResolver.registerContentObserver(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            true,
            observer
        )

        awaitClose {
            contentResolver.unregisterContentObserver(observer)
        }
    }.flowOn(Dispatchers.IO)

    override suspend fun resolvePickedUris(uris: List<Uri>): List<DevicePhoto> = withContext(Dispatchers.IO) {
        uris.mapIndexed { index, uri ->
            var displayName = "Photo ${index + 1}"
            var sizeBytes = 0L
            runCatching {
                contentResolver.query(
                    uri,
                    arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                    null,
                    null,
                    null
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (nameIdx >= 0) {
                            displayName = cursor.getString(nameIdx) ?: displayName
                        }
                        if (sizeIdx >= 0) {
                            sizeBytes = cursor.getLong(sizeIdx)
                        }
                    }
                }
            }
            val mimeType = contentResolver.getType(uri) ?: "image/*"
            DevicePhoto(
                id = uri.toString().hashCode().toLong(),
                contentUri = uri,
                displayName = displayName,
                dateModifiedSeconds = System.currentTimeMillis() / 1000L,
                width = 0,
                height = 0,
                sizeBytes = sizeBytes,
                mimeType = mimeType,
                bucketName = ""
            )
        }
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

                    photos.add(
                        DevicePhoto(
                            id = id,
                            contentUri = contentUri,
                            displayName = if (nameCol >= 0) cursor.getString(nameCol) ?: "Image" else "Image",
                            dateModifiedSeconds = if (dateCol >= 0) cursor.getLong(dateCol) else 0L,
                            width = width,
                            height = height,
                            sizeBytes = if (sizeCol >= 0) cursor.getLong(sizeCol) else 0L,
                            mimeType = if (mimeCol >= 0) cursor.getString(mimeCol) ?: "image/*" else "image/*",
                            bucketName = if (bucketCol >= 0) cursor.getString(bucketCol) ?: "" else ""
                        )
                    )
                }
            }
        }

        return photos
    }
}
