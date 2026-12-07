package com.example.ui.components

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed as gridItemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.itemsIndexed as staggeredItemsIndexed
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Precision
import coil.size.Scale
import com.example.R
import com.example.data.DevicePhoto
import com.example.util.GalleryImageLoader
import com.example.util.ShareHelper
import kotlin.math.roundToInt

@Composable
fun GridGalleryView(
    photos: List<DevicePhoto>,
    isSelectionMode: Boolean,
    selectedPhotoKeys: Set<String>,
    bottomPadding: Dp,
    onPhotoClick: (Int) -> Unit,
    onPhotoLongClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val gridState = rememberLazyGridState()
    val context = LocalContext.current
    val density = LocalDensity.current
    val imageLoader = remember(context) { GalleryImageLoader.get(context) }
    var isFastScrubbing by remember { mutableStateOf(false) }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val columns = when {
            maxWidth >= 840.dp -> 5
            maxWidth >= 600.dp -> 4
            else -> 3
        }
        val thumbSizePx = remember(maxWidth, columns, density) {
            with(density) { (maxWidth / columns).toPx().roundToInt().coerceIn(160, 260) }
        }
        val endPad = if (photos.size > 4) 38.dp else 12.dp
        val spacingPx = with(density) { 4.dp.toPx() }
        val estTileSizePx = with(density) {
            ((maxWidth - 12.dp - endPad - 4.dp * (columns - 1)) / columns).toPx()
        }.coerceAtLeast(1f)
        val estRowHeightPx = estTileSizePx + spacingPx
        val totalRows = ((photos.size + columns - 1) / columns).coerceAtLeast(1)

        LaunchedEffect(gridState.isScrollInProgress, isFastScrubbing, photos, thumbSizePx) {
            if (!gridState.isScrollInProgress && !isFastScrubbing && photos.isNotEmpty()) {
                val lastVisible = gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
                val prefetchEnd = (lastVisible + columns * 2).coerceAtMost(photos.lastIndex)
                for (i in (lastVisible + 1)..prefetchEnd) {
                    val p = photos[i]
                    if (p.isGif) continue
                    val key = thumbCacheKey(p, thumbSizePx)
                    if (GalleryImageLoader.getMemoryCachedBitmap(imageLoader, key) == null) {
                        imageLoader.enqueue(buildThumbnailRequest(context, p, thumbSizePx, key))
                    }
                }
            }
        }

        LazyVerticalGrid(
            state = gridState,
            columns = GridCells.Fixed(columns),
            contentPadding = PaddingValues(
                start = 12.dp,
                end = endPad,
                top = 8.dp,
                bottom = bottomPadding + 16.dp
            ),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier
                .fillMaxSize()
                .testTag("gallery_grid_view")
        ) {
            gridItemsIndexed(
                items = photos,
                key = { _, photo -> photo.uniqueKey },
                contentType = { _, photo -> photo.mediaType }
            ) { index, photo ->
                val isSelected = photo.uniqueKey in selectedPhotoKeys
                PhotoThumbnailTile(
                    index = index,
                    photo = photo,
                    imageLoader = imageLoader,
                    thumbSizePx = thumbSizePx,
                    aspectRatio = 1f,
                    isSelectionMode = isSelectionMode,
                    isSelected = isSelected,
                    isFastScrubbing = isFastScrubbing,
                    onPhotoClick = onPhotoClick,
                    onPhotoLongClick = onPhotoLongClick,
                    modifier = Modifier.testTag("grid_photo_$index")
                )
            }
        }

        VerticalFastScroller(
            photos = photos,
            scrollFraction = {
                val layoutInfo = gridState.layoutInfo
                val first = layoutInfo.visibleItemsInfo.firstOrNull()
                if (first == null) {
                    0f
                } else {
                    val rowHeight = (first.size.height + spacingPx).coerceAtLeast(1f)
                    val viewportRows = (layoutInfo.viewportSize.height.toFloat() / rowHeight).coerceAtLeast(1f)
                    val maxRow = (totalRows - viewportRows).coerceAtLeast(1f)
                    val firstRow = first.index / columns
                    val rowProgress = ((-first.offset.y).coerceAtLeast(0).toFloat() / rowHeight).coerceIn(0f, 1f)
                    ((firstRow + rowProgress) / maxRow).coerceIn(0f, 1f)
                }
            },
            canScrollForward = { gridState.canScrollForward },
            canScrollBackward = { gridState.canScrollBackward },
            onScrollToFraction = { fraction ->
                if (photos.isNotEmpty()) {
                    when {
                        fraction <= 0.001f -> gridState.scrollToItem(0, 0)
                        fraction >= 0.999f -> gridState.scrollToItem(photos.lastIndex, 100_000)
                        else -> {
                            val layoutInfo = gridState.layoutInfo
                            val rowHeight = layoutInfo.visibleItemsInfo.firstOrNull()?.let {
                                (it.size.height + spacingPx).coerceAtLeast(1f)
                            } ?: estRowHeightPx
                            val viewportRows = (layoutInfo.viewportSize.height.toFloat() / rowHeight).coerceAtLeast(1f)
                            val maxRow = (totalRows - viewportRows).coerceAtLeast(1f)
                            val exactRow = fraction * maxRow
                            val targetRow = exactRow.toInt().coerceIn(0, (totalRows - 1).coerceAtLeast(0))
                            val rowOffsetPx = ((exactRow - targetRow) * rowHeight).roundToInt().coerceAtLeast(0)
                            val targetIndex = (targetRow * columns).coerceIn(0, photos.lastIndex)
                            gridState.scrollToItem(targetIndex, rowOffsetPx)
                        }
                    }
                }
            },
            onScrubbingChange = { isFastScrubbing = it },
            bottomPadding = bottomPadding
        )
    }
}

@Composable
fun MosaicGalleryView(
    photos: List<DevicePhoto>,
    isSelectionMode: Boolean,
    selectedPhotoKeys: Set<String>,
    bottomPadding: Dp,
    onPhotoClick: (Int) -> Unit,
    onPhotoLongClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val staggeredState = rememberLazyStaggeredGridState()
    val context = LocalContext.current
    val density = LocalDensity.current
    val imageLoader = remember(context) { GalleryImageLoader.get(context) }
    var isFastScrubbing by remember { mutableStateOf(false) }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val columns = when {
            maxWidth >= 840.dp -> 4
            maxWidth >= 600.dp -> 3
            else -> 2
        }
        val thumbSizePx = remember(maxWidth, columns, density) {
            with(density) { (maxWidth / columns).toPx().roundToInt().coerceIn(180, 320) }
        }
        val endPad = if (photos.size > 4) 40.dp else 14.dp
        val spacingPx = with(density) { 8.dp.toPx() }
        val colWidthPx = with(density) {
            ((maxWidth - 14.dp - endPad - 8.dp * (columns - 1)) / columns).toPx()
        }.coerceAtLeast(1f)

        val avgRowHeightPx = remember(photos, colWidthPx, spacingPx) {
            if (photos.isEmpty()) {
                colWidthPx + spacingPx
            } else {
                val avgAspectInverse = photos.sumOf { 1.0 / it.aspectRatio.toDouble() }.toFloat() / photos.size
                (colWidthPx * avgAspectInverse + spacingPx).coerceAtLeast(1f)
            }
        }

        LaunchedEffect(staggeredState.isScrollInProgress, isFastScrubbing, photos, thumbSizePx) {
            if (!staggeredState.isScrollInProgress && !isFastScrubbing && photos.isNotEmpty()) {
                val lastVisible = staggeredState.layoutInfo.visibleItemsInfo.maxOfOrNull { it.index } ?: 0
                val prefetchEnd = (lastVisible + columns * 2).coerceAtMost(photos.lastIndex)
                for (i in (lastVisible + 1)..prefetchEnd) {
                    val p = photos[i]
                    if (p.isGif) continue
                    val key = thumbCacheKey(p, thumbSizePx)
                    if (GalleryImageLoader.getMemoryCachedBitmap(imageLoader, key) == null) {
                        imageLoader.enqueue(buildThumbnailRequest(context, p, thumbSizePx, key))
                    }
                }
            }
        }

        LazyVerticalStaggeredGrid(
            state = staggeredState,
            columns = StaggeredGridCells.Fixed(columns),
            contentPadding = PaddingValues(
                start = 14.dp,
                end = endPad,
                top = 8.dp,
                bottom = bottomPadding + 16.dp
            ),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalItemSpacing = 8.dp,
            modifier = Modifier
                .fillMaxSize()
                .testTag("gallery_mosaic_view")
        ) {
            staggeredItemsIndexed(
                items = photos,
                key = { _, photo -> photo.uniqueKey },
                contentType = { _, photo -> photo.mediaType }
            ) { index, photo ->
                val isSelected = photo.uniqueKey in selectedPhotoKeys
                PhotoThumbnailTile(
                    index = index,
                    photo = photo,
                    imageLoader = imageLoader,
                    thumbSizePx = thumbSizePx,
                    aspectRatio = photo.aspectRatio,
                    isSelectionMode = isSelectionMode,
                    isSelected = isSelected,
                    isFastScrubbing = isFastScrubbing,
                    cornerRadius = 14.dp,
                    onPhotoClick = onPhotoClick,
                    onPhotoLongClick = onPhotoLongClick,
                    modifier = Modifier.testTag("mosaic_photo_$index")
                )
            }
        }

        VerticalFastScroller(
            photos = photos,
            scrollFraction = {
                val layoutInfo = staggeredState.layoutInfo
                val first = layoutInfo.visibleItemsInfo.minByOrNull { it.index }
                if (first == null) {
                    0f
                } else {
                    val firstHeight = (first.size.height + spacingPx).coerceAtLeast(1f)
                    val subProgress = ((-first.offset.y).coerceAtLeast(0).toFloat() / firstHeight).coerceIn(0f, 1f)
                    val exactIndex = first.index + subProgress * columns
                    val viewportRows = (layoutInfo.viewportSize.height.toFloat() / avgRowHeightPx).coerceAtLeast(1f)
                    val maxFirstIndex = (photos.size - viewportRows * columns).coerceAtLeast(1f)
                    (exactIndex / maxFirstIndex).coerceIn(0f, 1f)
                }
            },
            canScrollForward = { staggeredState.canScrollForward },
            canScrollBackward = { staggeredState.canScrollBackward },
            onScrollToFraction = { fraction ->
                if (photos.isNotEmpty()) {
                    when {
                        fraction <= 0.001f -> staggeredState.scrollToItem(0, 0)
                        fraction >= 0.999f -> staggeredState.scrollToItem(photos.lastIndex, 100_000)
                        else -> {
                            val layoutInfo = staggeredState.layoutInfo
                            val viewportRows = (layoutInfo.viewportSize.height.toFloat() / avgRowHeightPx).coerceAtLeast(1f)
                            val maxFirstIndex = (photos.size - viewportRows * columns).coerceAtLeast(1f)
                            val exactIndex = fraction * maxFirstIndex
                            val targetIndex = exactIndex.toInt().coerceIn(0, photos.lastIndex)
                            val subFraction = ((exactIndex - targetIndex) / columns.toFloat()).coerceIn(0f, 1f)
                            val estItemHeight = (colWidthPx / photos[targetIndex].aspectRatio) + spacingPx
                            val offsetPx = (subFraction * estItemHeight).roundToInt().coerceAtLeast(0)
                            staggeredState.scrollToItem(targetIndex, offsetPx)
                        }
                    }
                }
            },
            onScrubbingChange = { isFastScrubbing = it },
            bottomPadding = bottomPadding
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PhotoThumbnailTile(
    index: Int,
    photo: DevicePhoto,
    imageLoader: ImageLoader,
    thumbSizePx: Int,
    aspectRatio: Float,
    isSelectionMode: Boolean,
    isSelected: Boolean,
    isFastScrubbing: Boolean,
    onPhotoClick: (Int) -> Unit,
    onPhotoLongClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 6.dp
) {
    val context = LocalContext.current
    val shape = remember(cornerRadius) { RoundedCornerShape(cornerRadius) }
    val cacheKey = remember(photo.uniqueKey, photo.dateModifiedSeconds, thumbSizePx) {
        thumbCacheKey(photo, thumbSizePx)
    }

    val cachedBitmap = remember(cacheKey, isFastScrubbing) {
        if (isFastScrubbing) {
            GalleryImageLoader.getMemoryCachedBitmap(imageLoader, cacheKey)
        } else {
            null
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(aspectRatio)
            .clip(shape)
            .background(
                if (isFastScrubbing && cachedBitmap == null) {
                    MaterialTheme.colorScheme.surfaceContainer
                } else {
                    MaterialTheme.colorScheme.surfaceVariant
                }
            )
            .then(
                if (isSelected) {
                    Modifier.border(
                        width = 3.dp,
                        color = MaterialTheme.colorScheme.primary,
                        shape = shape
                    )
                } else {
                    Modifier
                }
            )
            .combinedClickable(
                onClick = { onPhotoClick(index) },
                onLongClick = { onPhotoLongClick(photo.uniqueKey) }
            )
    ) {
        if (isFastScrubbing) {
            if (cachedBitmap != null) {
                val imageBitmap = remember(cachedBitmap) { cachedBitmap.asImageBitmap() }
                Image(
                    bitmap = imageBitmap,
                    contentDescription = photo.displayName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            // Otherwise leave clean neutral surface placeholder until scrubbing pauses or ends
        } else {
            val imageRequest = remember(cacheKey) {
                buildThumbnailRequest(context, photo, thumbSizePx, cacheKey)
            }
            AsyncImage(
                model = imageRequest,
                imageLoader = imageLoader,
                contentDescription = photo.displayName,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }

        if (photo.isVideo) {
            VideoDurationBadge(
                durationMs = photo.durationMs,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(6.dp)
            )
        } else if (photo.isGif) {
            GifBadge(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(6.dp)
            )
        }

        if (isSelectionMode) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp)
            ) {
                SelectionIndicatorBadge(isSelected = isSelected)
            }
        }
    }
}

private fun thumbCacheKey(photo: DevicePhoto, thumbSizePx: Int): String {
    return "thumb_${photo.uniqueKey}_${photo.dateModifiedSeconds}_$thumbSizePx"
}

private fun buildThumbnailRequest(
    context: Context,
    photo: DevicePhoto,
    thumbSizePx: Int,
    cacheKey: String
): ImageRequest {
    val builder = ImageRequest.Builder(context)
        .data(photo.contentUri)
        .size(thumbSizePx, thumbSizePx)
        .precision(Precision.INEXACT)
        .scale(Scale.FILL)
        .crossfade(false)
        .setParameter(GalleryImageLoader.PARAM_IS_VIDEO, photo.isVideo, null)
        .setParameter(GalleryImageLoader.PARAM_IS_GIF, photo.isGif, null)

    if (!photo.isGif) {
        builder
            .bitmapConfig(Bitmap.Config.RGB_565)
            .memoryCacheKey(cacheKey)
            .diskCacheKey(cacheKey)
            .setParameter(GalleryImageLoader.PARAM_IS_THUMBNAIL, true, null)
    }

    return builder.build()
}

@Composable
internal fun GifBadge(
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(Color.Black.copy(alpha = 0.68f))
            .padding(horizontal = 7.dp, vertical = 3.dp)
            .testTag("gif_badge"),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = stringResource(R.string.gif_badge_label),
            style = MaterialTheme.typography.labelSmall,
            color = Color.White
        )
    }
}

@Composable
internal fun VideoDurationBadge(
    durationMs: Long,
    modifier: Modifier = Modifier
) {
    val durationText = remember(durationMs) { ShareHelper.formatDuration(durationMs) }
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(Color.Black.copy(alpha = 0.68f))
            .padding(horizontal = 6.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Icon(
            imageVector = Icons.Rounded.PlayArrow,
            contentDescription = stringResource(R.string.video_badge_label),
            tint = Color.White,
            modifier = Modifier.size(13.dp)
        )
        Text(
            text = if (durationText.isNotBlank()) durationText else stringResource(R.string.video_badge_label),
            style = MaterialTheme.typography.labelSmall,
            color = Color.White
        )
    }
}

@Composable
internal fun SelectionIndicatorBadge(isSelected: Boolean) {
    Box(
        modifier = Modifier
            .size(24.dp)
            .clip(CircleShape)
            .background(
                if (isSelected) MaterialTheme.colorScheme.primary
                else Color.Black.copy(alpha = 0.45f)
            )
            .border(
                width = 1.5.dp,
                color = Color.White,
                shape = CircleShape
            ),
        contentAlignment = Alignment.Center
    ) {
        if (isSelected) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(15.dp)
            )
        }
    }
}
