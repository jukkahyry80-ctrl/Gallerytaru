package com.example.util

import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.BitmapDrawable
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.CancellationSignal
import android.provider.MediaStore
import android.util.Size
import coil.ImageLoader
import coil.decode.DataSource
import coil.disk.DiskCache
import coil.fetch.DrawableResult
import coil.fetch.FetchResult
import coil.fetch.Fetcher
import coil.memory.MemoryCache
import coil.request.Options
import coil.size.pxOrElse
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

object GalleryImageLoader {
    const val PARAM_IS_VIDEO = "is_video"
    const val PARAM_IS_THUMBNAIL = "is_thumbnail"

    @Volatile
    private var instance: ImageLoader? = null

    @OptIn(ExperimentalCoroutinesApi::class)
    fun get(context: Context): ImageLoader {
        return instance ?: synchronized(this) {
            instance ?: run {
                val appContext = context.applicationContext
                ImageLoader.Builder(appContext)
                    .memoryCache {
                        MemoryCache.Builder(appContext)
                            .maxSizePercent(0.32)
                            .build()
                    }
                    .diskCache {
                        DiskCache.Builder()
                            .directory(appContext.cacheDir.resolve("coil_thumb_cache"))
                            .maxSizeBytes(150L * 1024L * 1024L)
                            .build()
                    }
                    .fetcherDispatcher(Dispatchers.IO.limitedParallelism(4))
                    .decoderDispatcher(Dispatchers.Default.limitedParallelism(3))
                    .respectCacheHeaders(false)
                    .components {
                        add(MediaThumbnailFetcher.Factory(appContext))
                    }
                    .build()
                    .also { instance = it }
            }
        }
    }
}

private class MediaThumbnailFetcher(
    private val context: Context,
    private val uri: Uri,
    private val options: Options,
    private val imageLoader: ImageLoader,
    private val isVideo: Boolean
) : Fetcher {

    override suspend fun fetch(): FetchResult? {
        val targetW = options.size.width.pxOrElse { 360 }.coerceIn(96, 1080)
        val targetH = options.size.height.pxOrElse { 360 }.coerceIn(96, 1080)
        val diskKey = options.diskCacheKey

        // 1. Fast disk-cache hit for pre-resized thumbnails
        if (diskKey != null) {
            val cachedBitmap = readFromDiskCache(diskKey, options.config)
            if (cachedBitmap != null) {
                return DrawableResult(
                    drawable = BitmapDrawable(context.resources, cachedBitmap),
                    isSampled = true,
                    dataSource = DataSource.DISK
                )
            }
        }

        currentCoroutineContext().ensureActive()

        // 2. Cooperative cancellation signal for MediaStore thumbnail extraction
        val signal = CancellationSignal()
        val jobHandle = currentCoroutineContext()[Job]?.invokeOnCompletion {
            signal.cancel()
        }

        val bitmap = try {
            if (isVideo) {
                loadVideoThumbnail(targetW, targetH, signal)
            } else {
                loadPhotoThumbnail(targetW, targetH, signal)
            }
        } finally {
            jobHandle?.dispose()
        }

        currentCoroutineContext().ensureActive()

        if (bitmap == null) {
            // For non-video photos where OS loadThumbnail returned null (e.g. third-party URIs),
            // let Coil's built-in ContentUriFetcher handle full decoding if needed?
            // Actually Coil won't fall through once a Fetcher returns null unless Factory returns null,
            // so decode safely inline as fallback for photos:
            val fallback = if (!isVideo) decodeFallbackPhotoBitmap(targetW, targetH) else null
            if (fallback == null) return null
            if (diskKey != null) writeToDiskCache(diskKey, fallback)
            return DrawableResult(
                drawable = BitmapDrawable(context.resources, fallback),
                isSampled = true,
                dataSource = DataSource.DISK
            )
        }

        if (diskKey != null) {
            writeToDiskCache(diskKey, bitmap)
        }

        return DrawableResult(
            drawable = BitmapDrawable(context.resources, bitmap),
            isSampled = true,
            dataSource = DataSource.DISK
        )
    }

    private fun readFromDiskCache(key: String, config: Bitmap.Config): Bitmap? {
        val diskCache = imageLoader.diskCache ?: return null
        return runCatching {
            diskCache.openSnapshot(key)?.use { snapshot ->
                val decodeOpts = BitmapFactory.Options().apply {
                    inPreferredConfig = config
                }
                BitmapFactory.decodeFile(snapshot.data.toFile().path, decodeOpts)
            }
        }.getOrNull()
    }

    private fun writeToDiskCache(key: String, bitmap: Bitmap) {
        val diskCache = imageLoader.diskCache ?: return
        runCatching {
            val editor = diskCache.openEditor(key) ?: return
            try {
                editor.data.toFile().outputStream().buffered().use { out ->
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 86, out)
                }
                editor.commit()
            } catch (_: Throwable) {
                editor.abort()
            }
        }
    }

    private fun loadPhotoThumbnail(
        targetW: Int,
        targetH: Int,
        signal: CancellationSignal
    ): Bitmap? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val osThumb = runCatching {
                context.contentResolver.loadThumbnail(uri, Size(targetW, targetH), signal)
            }.getOrNull()
            if (osThumb != null) return osThumb
        }
        return decodeFallbackPhotoBitmap(targetW, targetH)
    }

    private fun decodeFallbackPhotoBitmap(targetW: Int, targetH: Int): Bitmap? {
        return runCatching {
            val boundsOpts = BitmapFactory.Options().apply {
                inJustDecodeBounds = true
            }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, boundsOpts)
            }

            var inSample = 1
            val rawW = boundsOpts.outWidth
            val rawH = boundsOpts.outHeight
            if (rawW > 0 && rawH > 0) {
                while ((rawW / (inSample * 2)) >= targetW && (rawH / (inSample * 2)) >= targetH) {
                    inSample *= 2
                }
            }

            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = inSample
                inPreferredConfig = options.config
            }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            }
        }.getOrNull()
    }

    private fun loadVideoThumbnail(
        targetW: Int,
        targetH: Int,
        signal: CancellationSignal
    ): Bitmap? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val thumb = runCatching {
                context.contentResolver.loadThumbnail(uri, Size(targetW, targetH), signal)
            }.getOrNull()
            if (thumb != null) return thumb
        } else {
            val id = runCatching { ContentUris.parseId(uri) }.getOrNull()
            if (id != null) {
                @Suppress("DEPRECATION")
                val legacyThumb = runCatching {
                    MediaStore.Video.Thumbnails.getThumbnail(
                        context.contentResolver,
                        id,
                        MediaStore.Video.Thumbnails.MINI_KIND,
                        null
                    )
                }.getOrNull()
                if (legacyThumb != null) return legacyThumb
            }
        }

        if (signal.isCanceled) return null

        return runCatching {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, uri)
                retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            } finally {
                retriever.release()
            }
        }.getOrNull()
    }

    class Factory(private val context: Context) : Fetcher.Factory<Uri> {
        override fun create(
            data: Uri,
            options: Options,
            imageLoader: ImageLoader
        ): Fetcher? {
            val paramIsVideo = options.parameters.value<Boolean>(GalleryImageLoader.PARAM_IS_VIDEO)
            val paramIsThumbnail = options.parameters.value<Boolean>(GalleryImageLoader.PARAM_IS_THUMBNAIL) == true
            val isVideo = paramIsVideo ?: data.toString().contains("/video/")

            // Handle all explicit thumbnail requests (photos & videos) and all videos
            return if (paramIsThumbnail || isVideo) {
                MediaThumbnailFetcher(
                    context = context,
                    uri = data,
                    options = options,
                    imageLoader = imageLoader,
                    isVideo = isVideo
                )
            } else {
                null
            }
        }
    }
}
