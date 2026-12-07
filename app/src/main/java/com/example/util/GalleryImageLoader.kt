package com.example.util

import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.drawable.BitmapDrawable
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.CancellationSignal
import android.provider.MediaStore
import android.util.Size
import coil.ImageLoader
import coil.decode.DataSource
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder
import coil.disk.DiskCache
import coil.fetch.DrawableResult
import coil.fetch.FetchResult
import coil.fetch.Fetcher
import coil.memory.MemoryCache
import coil.request.Options
import coil.size.pxOrElse
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import java.util.Collections

object GalleryImageLoader {
    const val PARAM_IS_VIDEO = "is_video"
    const val PARAM_IS_THUMBNAIL = "is_thumbnail"
    const val PARAM_IS_GIF = "is_gif"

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
                            .maxSizePercent(0.35)
                            .build()
                    }
                    .diskCache {
                        DiskCache.Builder()
                            .directory(appContext.cacheDir.resolve("coil_thumb_cache"))
                            .maxSizeBytes(180L * 1024L * 1024L)
                            .build()
                    }
                    .fetcherDispatcher(Dispatchers.IO.limitedParallelism(8))
                    .decoderDispatcher(Dispatchers.Default.limitedParallelism(4))
                    .allowHardware(false)
                    .respectCacheHeaders(false)
                    .components {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                            add(ImageDecoderDecoder.Factory())
                        } else {
                            add(GifDecoder.Factory())
                        }
                        add(MediaThumbnailFetcher.Factory(appContext))
                    }
                    .build()
                    .also { instance = it }
            }
        }
    }

    fun getMemoryCachedBitmap(imageLoader: ImageLoader, memoryCacheKey: String): Bitmap? {
        return imageLoader.memoryCache?.get(MemoryCache.Key(memoryCacheKey))?.bitmap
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
        val targetW = options.size.width.pxOrElse { 256 }.coerceIn(96, 1080)
        val targetH = options.size.height.pxOrElse { 256 }.coerceIn(96, 1080)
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

        val rawBitmap = try {
            if (isVideo) {
                loadVideoThumbnail(targetW, targetH, signal)
            } else {
                loadPhotoThumbnail(targetW, targetH, signal)
            }
        } finally {
            jobHandle?.dispose()
        }

        currentCoroutineContext().ensureActive()

        val bitmap = rawBitmap?.let { normalizeThumbnailBitmap(it, targetW, targetH, options.config) }
        if (bitmap == null) {
            val fallback = if (!isVideo) {
                decodeFallbackPhotoBitmap(targetW, targetH)
                    ?.let { normalizeThumbnailBitmap(it, targetW, targetH, options.config) }
            } else {
                null
            }
            if (fallback == null) return null
            scheduleDiskCacheWrite(diskKey, fallback)
            return DrawableResult(
                drawable = BitmapDrawable(context.resources, fallback),
                isSampled = true,
                dataSource = DataSource.DISK
            )
        }

        // Persist asynchronously so the UI renders immediately without waiting on JPEG compression
        scheduleDiskCacheWrite(diskKey, bitmap)

        return DrawableResult(
            drawable = BitmapDrawable(context.resources, bitmap),
            isSampled = true,
            dataSource = DataSource.DISK
        )
    }

    private fun normalizeThumbnailBitmap(
        source: Bitmap,
        targetW: Int,
        targetH: Int,
        preferredConfig: Bitmap.Config
    ): Bitmap {
        val srcW = source.width
        val srcH = source.height
        if (srcW <= 0 || srcH <= 0) return source

        val maxAllowedW = (targetW * 1.35f).toInt().coerceAtLeast(targetW)
        val maxAllowedH = (targetH * 1.35f).toInt().coerceAtLeast(targetH)
        val needsDownscale = srcW > maxAllowedW || srcH > maxAllowedH
        val targetConfig = if (preferredConfig == Bitmap.Config.RGB_565 && !source.hasAlpha()) {
            Bitmap.Config.RGB_565
        } else if (source.config == Bitmap.Config.HARDWARE) {
            Bitmap.Config.ARGB_8888
        } else {
            source.config ?: Bitmap.Config.ARGB_8888
        }

        if (!needsDownscale && source.config == targetConfig) {
            return source
        }

        val scale = if (needsDownscale) {
            minOf(targetW.toFloat() / srcW.toFloat(), targetH.toFloat() / srcH.toFloat())
                .coerceAtMost(1f)
        } else {
            1f
        }
        val outW = (srcW * scale).toInt().coerceAtLeast(1)
        val outH = (srcH * scale).toInt().coerceAtLeast(1)

        return runCatching {
            val out = Bitmap.createBitmap(outW, outH, targetConfig)
            val canvas = Canvas(out)
            val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
            canvas.drawBitmap(source, null, Rect(0, 0, outW, outH), paint)
            out
        }.getOrElse { source }
    }

    private fun readFromDiskCache(key: String, config: Bitmap.Config): Bitmap? {
        val diskCache = imageLoader.diskCache ?: return null
        return runCatching {
            diskCache.openSnapshot(key)?.use { snapshot ->
                val decodeOpts = BitmapFactory.Options().apply {
                    inPreferredConfig = if (config == Bitmap.Config.RGB_565) {
                        Bitmap.Config.RGB_565
                    } else {
                        Bitmap.Config.ARGB_8888
                    }
                }
                BitmapFactory.decodeFile(snapshot.data.toFile().path, decodeOpts)
            }
        }.getOrNull()
    }

    private fun scheduleDiskCacheWrite(key: String?, bitmap: Bitmap) {
        if (key == null) return
        val diskCache = imageLoader.diskCache ?: return
        if (!inFlightDiskWrites.add(key)) return
        diskWriteScope.launch {
            try {
                writeToDiskCache(diskCache, key, bitmap)
            } finally {
                inFlightDiskWrites.remove(key)
            }
        }
    }

    private fun writeToDiskCache(diskCache: DiskCache, key: String, bitmap: Bitmap) {
        if (bitmap.isRecycled) return
        runCatching {
            val editor = diskCache.openEditor(key) ?: return
            try {
                editor.data.toFile().outputStream().buffered().use { out ->
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 84, out)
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
                inPreferredConfig = if (options.config == Bitmap.Config.RGB_565) {
                    Bitmap.Config.RGB_565
                } else {
                    Bitmap.Config.ARGB_8888
                }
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

    companion object {
        @OptIn(ExperimentalCoroutinesApi::class)
        private val diskWriteScope = CoroutineScope(
            SupervisorJob() + Dispatchers.IO.limitedParallelism(2)
        )
        private val inFlightDiskWrites: MutableSet<String> =
            Collections.synchronizedSet(HashSet())
    }

    class Factory(private val context: Context) : Fetcher.Factory<Uri> {
        override fun create(
            data: Uri,
            options: Options,
            imageLoader: ImageLoader
        ): Fetcher? {
            val paramIsVideo = options.parameters.value<Boolean>(GalleryImageLoader.PARAM_IS_VIDEO)
            val paramIsThumbnail = options.parameters.value<Boolean>(GalleryImageLoader.PARAM_IS_THUMBNAIL) == true
            val paramIsGif = options.parameters.value<Boolean>(GalleryImageLoader.PARAM_IS_GIF)
            val isVideo = paramIsVideo ?: data.toString().contains("/video/")
            val isGif = paramIsGif ?: (!isVideo && context.contentResolver.getType(data)?.equals("image/gif", ignoreCase = true) == true)

            // Let GIFs use Coil's default ContentUriFetcher + GifDecoder/ImageDecoderDecoder so they animate
            return if (!isGif && (paramIsThumbnail || isVideo)) {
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
