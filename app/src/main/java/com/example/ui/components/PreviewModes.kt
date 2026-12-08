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
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items as staggeredItems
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
import com.example.data.GalleryDateSection
import com.example.data.IndexedPhoto
import com.example.util.GalleryImageLoader
import com.example.util.ShareHelper
import kotlin.math.roundToInt

private sealed interface SectionedGalleryItem {
    val key: String
    val contentType: String

    data class DateHeader(
        val section: GalleryDateSection,
        val isFirstSection: Boolean
    ) : SectionedGalleryItem {
        override val key: String = "header_${section.dateKey}_${isFirstSection}"
        override val contentType: String = "date_header"
    }

    data class PhotoItem(
        val indexedPhoto: IndexedPhoto
    ) : SectionedGalleryItem {
        override val key: String = indexedPhoto.photo.uniqueKey
        override val contentType: String = indexedPhoto.photo.mediaType.name
    }
}

internal class SectionedScrollLookup(
    val itemTops: FloatArray,
    val itemPhotoIndices: IntArray,
    val totalHeightPx: Float
) {
    fun findItemIndexAtY(targetY: Float): Int {
        if (itemTops.isEmpty()) return 0
        var low = 0
        var high = itemTops.lastIndex
        var best = 0
        while (low <= high) {
            val mid = (low + high) ushr 1
            if (itemTops[mid] <= targetY) {
                best = mid
                low = mid + 1
            } else {
                high = mid - 1
            }
        }
        // Step back to first item sharing the exact same row top
        val matchedTop = itemTops[best]
        while (best > 0 && itemTops[best - 1] == matchedTop) {
            best--
        }
        return best
    }

    fun photoIndexForFraction(fraction: Float, viewportHeightPx: Float): Int {
        if (itemPhotoIndices.isEmpty()) return 0
        val maxScroll = (totalHeightPx - viewportHeightPx).coerceAtLeast(1f)
        val itemIdx = findItemIndexAtY(fraction.coerceIn(0f, 1f) * maxScroll)
        return itemPhotoIndices[itemIdx.coerceIn(0, itemPhotoIndices.lastIndex)]
    }
}

private fun flattenSections(sections: List<GalleryDateSection>): List<SectionedGalleryItem> {
    if (sections.isEmpty()) return emptyList()
    return buildList {
        sections.forEachIndexed { sectionIndex, section ->
            add(SectionedGalleryItem.DateHeader(section = section, isFirstSection = sectionIndex == 0))
            section.items.forEach { indexedPhoto ->
                add(SectionedGalleryItem.PhotoItem(indexedPhoto))
            }
        }
    }
}

@Composable
fun GridGalleryView(
    photos: List<DevicePhoto>,
    sections: List<GalleryDateSection>,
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

    val gridItems = remember(sections) { flattenSections(sections) }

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
        val firstHeaderHeightPx = with(density) { 44.dp.toPx() }
        val nextHeaderHeightPx = with(density) { 56.dp.toPx() }
        val estTileSizePx = with(density) {
            ((maxWidth - 12.dp - endPad - 4.dp * (columns - 1)) / columns).toPx()
        }.coerceAtLeast(1f)

        val scrollLookup = remember(gridItems, columns, estTileSizePx, spacingPx) {
            val tops = FloatArray(gridItems.size)
            val photoIndices = IntArray(gridItems.size)
            var currentY = 0f
            var colInRow = 0
            var rowTopY = 0f
            gridItems.forEachIndexed { idx, item ->
                when (item) {
                    is SectionedGalleryItem.DateHeader -> {
                        if (colInRow > 0) {
                            currentY = rowTopY + estTileSizePx + spacingPx
                            colInRow = 0
                        }
                        tops[idx] = currentY
                        photoIndices[idx] = item.section.items.firstOrNull()?.flatIndex ?: 0
                        val h = if (item.isFirstSection) firstHeaderHeightPx else nextHeaderHeightPx
                        currentY += h + spacingPx
                    }
                    is SectionedGalleryItem.PhotoItem -> {
                        if (colInRow == 0) {
                            rowTopY = currentY
                        }
                        tops[idx] = rowTopY
                        photoIndices[idx] = item.indexedPhoto.flatIndex
                        colInRow++
                        if (colInRow >= columns) {
                            currentY = rowTopY + estTileSizePx + spacingPx
                            colInRow = 0
                        }
                    }
                }
            }
            if (colInRow > 0) {
                currentY = rowTopY + estTileSizePx + spacingPx
            }
            val totalHeight = (currentY - spacingPx).coerceAtLeast(1f)
            SectionedScrollLookup(tops, photoIndices, totalHeight)
        }

        LaunchedEffect(gridState.isScrollInProgress, isFastScrubbing, gridItems, thumbSizePx) {
            if (!gridState.isScrollInProgress && !isFastScrubbing && gridItems.isNotEmpty()) {
                val lastVisible = gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
                val prefetchEnd = (lastVisible + columns * 2).coerceAtMost(gridItems.lastIndex)
                for (i in (lastVisible + 1)..prefetchEnd) {
                    val item = gridItems[i] as? SectionedGalleryItem.PhotoItem ?: continue
                    val p = item.indexedPhoto.photo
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
            gridItems(
                items = gridItems,
                key = { item -> item.key },
                span = { item ->
                    when (item) {
                        is SectionedGalleryItem.DateHeader -> GridItemSpan(maxLineSpan)
                        is SectionedGalleryItem.PhotoItem -> GridItemSpan(1)
                    }
                },
                contentType = { item -> item.contentType }
            ) { item ->
                when (item) {
                    is SectionedGalleryItem.DateHeader -> {
                        DateSectionHeader(
                            section = item.section,
                            isFirstSection = item.isFirstSection
                        )
                    }

                    is SectionedGalleryItem.PhotoItem -> {
                        val indexed = item.indexedPhoto
                        val photo = indexed.photo
                        val isSelected = photo.uniqueKey in selectedPhotoKeys
                        PhotoThumbnailTile(
                            index = indexed.flatIndex,
                            photo = photo,
                            imageLoader = imageLoader,
                            thumbSizePx = thumbSizePx,
                            aspectRatio = 1f,
                            isSelectionMode = isSelectionMode,
                            isSelected = isSelected,
                            isFastScrubbing = isFastScrubbing,
                            onPhotoClick = onPhotoClick,
                            onPhotoLongClick = onPhotoLongClick,
                            modifier = Modifier.testTag("grid_photo_${indexed.flatIndex}")
                        )
                    }
                }
            }
        }

        VerticalFastScroller(
            photos = photos,
            scrollFraction = {
                val layoutInfo = gridState.layoutInfo
                val first = layoutInfo.visibleItemsInfo.firstOrNull()
                if (first == null || scrollLookup.itemTops.isEmpty()) {
                    0f
                } else {
                    val viewportHeight = layoutInfo.viewportSize.height.toFloat().coerceAtLeast(1f)
                    val maxScroll = (scrollLookup.totalHeightPx - viewportHeight).coerceAtLeast(1f)
                    val safeIdx = first.index.coerceIn(0, scrollLookup.itemTops.lastIndex)
                    val currentY = scrollLookup.itemTops[safeIdx] + (-first.offset.y).coerceAtLeast(0)
                    (currentY / maxScroll).coerceIn(0f, 1f)
                }
            },
            canScrollForward = { gridState.canScrollForward },
            canScrollBackward = { gridState.canScrollBackward },
            onScrollToFraction = { fraction ->
                if (gridItems.isNotEmpty()) {
                    when {
                        fraction <= 0.001f -> gridState.scrollToItem(0, 0)
                        fraction >= 0.999f -> gridState.scrollToItem(gridItems.lastIndex, 100_000)
                        else -> {
                            val layoutInfo = gridState.layoutInfo
                            val viewportHeight = layoutInfo.viewportSize.height.toFloat().coerceAtLeast(1f)
                            val maxScroll = (scrollLookup.totalHeightPx - viewportHeight).coerceAtLeast(1f)
                            val targetY = fraction * maxScroll
                            val targetIdx = scrollLookup.findItemIndexAtY(targetY)
                            val offsetPx = (targetY - scrollLookup.itemTops[targetIdx])
                                .roundToInt()
                                .coerceAtLeast(0)
                            gridState.scrollToItem(targetIdx, offsetPx)
                        }
                    }
                }
            },
            onScrubbingChange = { isFastScrubbing = it },
            bottomPadding = bottomPadding,
            photoIndexForFraction = { fraction ->
                val viewportHeight = gridState.layoutInfo.viewportSize.height.toFloat().coerceAtLeast(1f)
                scrollLookup.photoIndexForFraction(fraction, viewportHeight)
            }
        )
    }
}

@Composable
fun MosaicGalleryView(
    photos: List<DevicePhoto>,
    sections: List<GalleryDateSection>,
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

    val mosaicItems = remember(sections) { flattenSections(sections) }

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
        val firstHeaderHeightPx = with(density) { 44.dp.toPx() }
        val nextHeaderHeightPx = with(density) { 56.dp.toPx() }
        val colWidthPx = with(density) {
            ((maxWidth - 14.dp - endPad - 8.dp * (columns - 1)) / columns).toPx()
        }.coerceAtLeast(1f)

        val scrollLookup = remember(mosaicItems, columns, colWidthPx, spacingPx) {
            val tops = FloatArray(mosaicItems.size)
            val photoIndices = IntArray(mosaicItems.size)
            val laneHeights = FloatArray(columns)
            mosaicItems.forEachIndexed { idx, item ->
                when (item) {
                    is SectionedGalleryItem.DateHeader -> {
                        val maxLane = laneHeights.maxOrNull() ?: 0f
                        tops[idx] = maxLane
                        photoIndices[idx] = item.section.items.firstOrNull()?.flatIndex ?: 0
                        val h = if (item.isFirstSection) firstHeaderHeightPx else nextHeaderHeightPx
                        val nextBase = maxLane + h + spacingPx
                        for (c in 0 until columns) {
                            laneHeights[c] = nextBase
                        }
                    }
                    is SectionedGalleryItem.PhotoItem -> {
                        var minLane = 0
                        for (c in 1 until columns) {
                            if (laneHeights[c] < laneHeights[minLane]) {
                                minLane = c
                            }
                        }
                        tops[idx] = laneHeights[minLane]
                        photoIndices[idx] = item.indexedPhoto.flatIndex
                        val tileH = (colWidthPx / item.indexedPhoto.photo.aspectRatio)
                        laneHeights[minLane] += tileH + spacingPx
                    }
                }
            }
            val totalHeight = ((laneHeights.maxOrNull() ?: 0f) - spacingPx).coerceAtLeast(1f)
            SectionedScrollLookup(tops, photoIndices, totalHeight)
        }

        LaunchedEffect(staggeredState.isScrollInProgress, isFastScrubbing, mosaicItems, thumbSizePx) {
            if (!staggeredState.isScrollInProgress && !isFastScrubbing && mosaicItems.isNotEmpty()) {
                val lastVisible = staggeredState.layoutInfo.visibleItemsInfo.maxOfOrNull { it.index } ?: 0
                val prefetchEnd = (lastVisible + columns * 2).coerceAtMost(mosaicItems.lastIndex)
                for (i in (lastVisible + 1)..prefetchEnd) {
                    val item = mosaicItems[i] as? SectionedGalleryItem.PhotoItem ?: continue
                    val p = item.indexedPhoto.photo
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
            staggeredItems(
                items = mosaicItems,
                key = { item -> item.key },
                span = { item ->
                    when (item) {
                        is SectionedGalleryItem.DateHeader -> StaggeredGridItemSpan.FullLine
                        is SectionedGalleryItem.PhotoItem -> StaggeredGridItemSpan.SingleLane
                    }
                },
                contentType = { item -> item.contentType }
            ) { item ->
                when (item) {
                    is SectionedGalleryItem.DateHeader -> {
                        DateSectionHeader(
                            section = item.section,
                            isFirstSection = item.isFirstSection
                        )
                    }

                    is SectionedGalleryItem.PhotoItem -> {
                        val indexed = item.indexedPhoto
                        val photo = indexed.photo
                        val isSelected = photo.uniqueKey in selectedPhotoKeys
                        PhotoThumbnailTile(
                            index = indexed.flatIndex,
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
                            modifier = Modifier.testTag("mosaic_photo_${indexed.flatIndex}")
                        )
                    }
                }
            }
        }

        VerticalFastScroller(
            photos = photos,
            scrollFraction = {
                val layoutInfo = staggeredState.layoutInfo
                val first = layoutInfo.visibleItemsInfo.minByOrNull { it.index }
                if (first == null || scrollLookup.itemTops.isEmpty()) {
                    0f
                } else {
                    val viewportHeight = layoutInfo.viewportSize.height.toFloat().coerceAtLeast(1f)
                    val maxScroll = (scrollLookup.totalHeightPx - viewportHeight).coerceAtLeast(1f)
                    val safeIdx = first.index.coerceIn(0, scrollLookup.itemTops.lastIndex)
                    val currentY = scrollLookup.itemTops[safeIdx] + (-first.offset.y).coerceAtLeast(0)
                    (currentY / maxScroll).coerceIn(0f, 1f)
                }
            },
            canScrollForward = { staggeredState.canScrollForward },
            canScrollBackward = { staggeredState.canScrollBackward },
            onScrollToFraction = { fraction ->
                if (mosaicItems.isNotEmpty()) {
                    when {
                        fraction <= 0.001f -> staggeredState.scrollToItem(0, 0)
                        fraction >= 0.999f -> staggeredState.scrollToItem(mosaicItems.lastIndex, 100_000)
                        else -> {
                            val layoutInfo = staggeredState.layoutInfo
                            val viewportHeight = layoutInfo.viewportSize.height.toFloat().coerceAtLeast(1f)
                            val maxScroll = (scrollLookup.totalHeightPx - viewportHeight).coerceAtLeast(1f)
                            val targetY = fraction * maxScroll
                            val targetIdx = scrollLookup.findItemIndexAtY(targetY)
                            val offsetPx = (targetY - scrollLookup.itemTops[targetIdx])
                                .roundToInt()
                                .coerceAtLeast(0)
                            staggeredState.scrollToItem(targetIdx, offsetPx)
                        }
                    }
                }
            },
            onScrubbingChange = { isFastScrubbing = it },
            bottomPadding = bottomPadding,
            photoIndexForFraction = { fraction ->
                val viewportHeight = staggeredState.layoutInfo.viewportSize.height.toFloat().coerceAtLeast(1f)
                scrollLookup.photoIndexForFraction(fraction, viewportHeight)
            }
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
