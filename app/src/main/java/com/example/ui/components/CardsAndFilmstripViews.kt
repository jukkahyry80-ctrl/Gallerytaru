package com.example.ui.components

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed as listItemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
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
fun CardsGalleryView(
    photos: List<DevicePhoto>,
    isSelectionMode: Boolean,
    selectedPhotoKeys: Set<String>,
    bottomPadding: Dp,
    onPhotoClick: (Int) -> Unit,
    onPhotoLongClick: (String) -> Unit,
    onSharePhoto: (DevicePhoto) -> Unit,
    onDeletePhoto: (DevicePhoto) -> Unit,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()
    val context = LocalContext.current
    val density = LocalDensity.current
    val imageLoader = remember(context) { GalleryImageLoader.get(context) }
    val endPad = if (photos.size > 2) 42.dp else 16.dp
    var isFastScrubbing by remember { mutableStateOf(false) }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val cardWidthPx = with(density) {
            (maxWidth - 16.dp - endPad).coerceAtMost(620.dp).toPx()
        }.coerceAtLeast(1f)
        val spacingPx = with(density) { 16.dp.toPx() }
        val footerPx = with(density) { 74.dp.toPx() }
        val avgCardHeightPx = remember(photos, cardWidthPx, spacingPx, footerPx) {
            if (photos.isEmpty()) {
                cardWidthPx + footerPx + spacingPx
            } else {
                val avgAspectInv = photos.sumOf {
                    1.0 / it.aspectRatio.coerceIn(0.75f, 1.8f).toDouble()
                }.toFloat() / photos.size
                (cardWidthPx * avgAspectInv + footerPx + spacingPx).coerceAtLeast(1f)
            }
        }

        LaunchedEffect(listState.isScrollInProgress, isFastScrubbing, photos) {
            if (!listState.isScrollInProgress && !isFastScrubbing && photos.isNotEmpty()) {
                val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
                val prefetchEnd = (lastVisible + 3).coerceAtMost(photos.lastIndex)
                for (i in (lastVisible + 1)..prefetchEnd) {
                    val p = photos[i]
                    if (p.isGif) continue
                    val key = cardCacheKey(p)
                    if (GalleryImageLoader.getMemoryCachedBitmap(imageLoader, key) == null) {
                        imageLoader.enqueue(buildCardImageRequest(context, p, key))
                    }
                }
            }
        }

        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(
                start = 16.dp,
                end = endPad,
                top = 8.dp,
                bottom = bottomPadding + 20.dp
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxSize()
                .testTag("gallery_cards_view")
        ) {
            listItemsIndexed(
                items = photos,
                key = { _, photo -> photo.uniqueKey },
                contentType = { _, photo -> photo.mediaType }
            ) { index, photo ->
                val isSelected = photo.uniqueKey in selectedPhotoKeys
                PhotoFeedCard(
                    index = index,
                    photo = photo,
                    imageLoader = imageLoader,
                    isSelectionMode = isSelectionMode,
                    isSelected = isSelected,
                    isFastScrubbing = isFastScrubbing,
                    onPhotoClick = onPhotoClick,
                    onPhotoLongClick = onPhotoLongClick,
                    onSharePhoto = onSharePhoto,
                    onDeletePhoto = onDeletePhoto,
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 620.dp)
                        .testTag("card_photo_$index")
                )
            }
        }

        VerticalFastScroller(
            photos = photos,
            scrollFraction = {
                val layoutInfo = listState.layoutInfo
                val first = layoutInfo.visibleItemsInfo.firstOrNull()
                if (first == null) {
                    0f
                } else {
                    val firstHeight = (first.size + spacingPx).coerceAtLeast(1f)
                    val subProgress = ((-first.offset).coerceAtLeast(0).toFloat() / firstHeight).coerceIn(0f, 1f)
                    val exactIndex = first.index + subProgress
                    val viewportCards = (layoutInfo.viewportSize.height.toFloat() / avgCardHeightPx).coerceAtLeast(1f)
                    val maxIndex = (photos.size - viewportCards).coerceAtLeast(1f)
                    (exactIndex / maxIndex).coerceIn(0f, 1f)
                }
            },
            canScrollForward = { listState.canScrollForward },
            canScrollBackward = { listState.canScrollBackward },
            onScrollToFraction = { fraction ->
                if (photos.isNotEmpty()) {
                    when {
                        fraction <= 0.001f -> listState.scrollToItem(0, 0)
                        fraction >= 0.999f -> listState.scrollToItem(photos.lastIndex, 100_000)
                        else -> {
                            val layoutInfo = listState.layoutInfo
                            val viewportCards = (layoutInfo.viewportSize.height.toFloat() / avgCardHeightPx).coerceAtLeast(1f)
                            val maxIndex = (photos.size - viewportCards).coerceAtLeast(1f)
                            val exactIndex = fraction * maxIndex
                            val targetIndex = exactIndex.toInt().coerceIn(0, photos.lastIndex)
                            val estCardHeight = (cardWidthPx / photos[targetIndex].aspectRatio.coerceIn(0.75f, 1.8f)) + footerPx + spacingPx
                            val offsetPx = ((exactIndex - targetIndex) * estCardHeight).roundToInt().coerceAtLeast(0)
                            listState.scrollToItem(targetIndex, offsetPx)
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
fun FilmstripGalleryView(
    photos: List<DevicePhoto>,
    activeIndex: Int,
    isSelectionMode: Boolean,
    selectedPhotoKeys: Set<String>,
    bottomPadding: Dp,
    onSelectFilmstripIndex: (Int) -> Unit,
    onOpenHeroFullscreen: (Int) -> Unit,
    onPhotoLongClick: (String) -> Unit,
    onSharePhoto: (DevicePhoto) -> Unit,
    onDeletePhoto: (DevicePhoto) -> Unit,
    modifier: Modifier = Modifier
) {
    if (photos.isEmpty()) return
    val safeIndex = activeIndex.coerceIn(0, photos.lastIndex)
    val activePhoto = photos[safeIndex]
    val stripState = rememberLazyListState()
    val context = LocalContext.current
    val imageLoader = remember(context) { GalleryImageLoader.get(context) }

    val heroRequest = remember(activePhoto.uniqueKey, activePhoto.dateModifiedSeconds, activePhoto.isGif) {
        val key = "hero_${activePhoto.uniqueKey}_${activePhoto.dateModifiedSeconds}_1080"
        val builder = ImageRequest.Builder(context)
            .data(activePhoto.contentUri)
            .size(1080, 1080)
            .precision(Precision.INEXACT)
            .crossfade(false)
            .setParameter(GalleryImageLoader.PARAM_IS_VIDEO, activePhoto.isVideo, null)
            .setParameter(GalleryImageLoader.PARAM_IS_GIF, activePhoto.isGif, null)
        if (!activePhoto.isGif) {
            builder
                .memoryCacheKey(key)
                .diskCacheKey(key)
                .setParameter(GalleryImageLoader.PARAM_IS_THUMBNAIL, true, null)
        }
        builder.build()
    }

    LaunchedEffect(safeIndex) {
        stripState.animateScrollToItem(safeIndex)
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .padding(bottom = bottomPadding)
            .testTag("gallery_filmstrip_view")
    ) {
        val isWide = maxWidth >= 700.dp

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Hero preview stage
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    tonalElevation = 2.dp,
                    modifier = if (isWide) {
                        Modifier
                            .fillMaxHeight()
                            .widthIn(max = 720.dp)
                    } else {
                        Modifier.fillMaxSize()
                    }
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clickable { onOpenHeroFullscreen(safeIndex) }
                            .testTag("filmstrip_hero_image")
                    ) {
                        AsyncImage(
                            model = heroRequest,
                            imageLoader = imageLoader,
                            contentDescription = activePhoto.displayName,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .background(MaterialTheme.colorScheme.surfaceContainer)
                        )

                        if (activePhoto.isVideo) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .size(56.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.6f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = stringResource(R.string.video_play),
                                    tint = Color.White,
                                    modifier = Modifier.size(34.dp)
                                )
                            }
                        } else if (activePhoto.isGif) {
                            GifBadge(
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(14.dp)
                            )
                        }

                        // Subtle bottom gradient scrim with title, Delete & Share CTAs
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            Color.Transparent,
                                            Color.Black.copy(alpha = 0.72f)
                                        )
                                    )
                                )
                                .padding(horizontal = 16.dp, vertical = 14.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = activePhoto.displayName,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val dateText = remember(activePhoto.dateModifiedSeconds) {
                                        ShareHelper.formatPhotoDate(activePhoto.dateModifiedSeconds)
                                    }
                                    val durationText = remember(activePhoto.durationMs) {
                                        ShareHelper.formatDuration(activePhoto.durationMs)
                                    }
                                    val metaParts = buildList {
                                        if (activePhoto.isVideo) {
                                            add(
                                                if (durationText.isNotBlank()) durationText
                                                else stringResource(R.string.video_badge_label)
                                            )
                                        }
                                        if (dateText.isNotBlank()) add(dateText)
                                        if (activePhoto.bucketName.isNotBlank()) add(activePhoto.bucketName)
                                    }.joinToString(" • ")
                                    if (metaParts.isNotBlank()) {
                                        Text(
                                            text = metaParts,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = Color.White.copy(alpha = 0.82f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.width(12.dp))

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    IconButton(
                                        onClick = { onDeletePhoto(activePhoto) },
                                        colors = IconButtonDefaults.iconButtonColors(
                                            containerColor = Color.Black.copy(alpha = 0.45f),
                                            contentColor = Color.White
                                        ),
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("filmstrip_delete_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Delete,
                                            contentDescription = stringResource(R.string.action_delete)
                                        )
                                    }

                                    Button(
                                        onClick = { onSharePhoto(activePhoto) },
                                        shape = RoundedCornerShape(24.dp),
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("filmstrip_share_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Share,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = stringResource(R.string.action_share),
                                            style = MaterialTheme.typography.labelLarge
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Horizontal filmstrip scrubber
            LazyRow(
                state = stripState,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(horizontal = 4.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(84.dp)
                    .testTag("filmstrip_thumbnail_row")
            ) {
                listItemsIndexed(
                    items = photos,
                    key = { _, photo -> photo.uniqueKey },
                    contentType = { _, photo -> photo.mediaType }
                ) { index, photo ->
                    val isCurrent = index == safeIndex
                    val isSelected = photo.uniqueKey in selectedPhotoKeys
                    FilmstripThumbnail(
                        index = index,
                        photo = photo,
                        imageLoader = imageLoader,
                        isCurrent = isCurrent,
                        isSelectionMode = isSelectionMode,
                        isSelected = isSelected,
                        onSelectIndex = onSelectFilmstripIndex,
                        onLongClick = onPhotoLongClick,
                        modifier = Modifier.testTag("filmstrip_thumb_$index")
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PhotoFeedCard(
    index: Int,
    photo: DevicePhoto,
    imageLoader: ImageLoader,
    isSelectionMode: Boolean,
    isSelected: Boolean,
    isFastScrubbing: Boolean,
    onPhotoClick: (Int) -> Unit,
    onPhotoLongClick: (String) -> Unit,
    onSharePhoto: (DevicePhoto) -> Unit,
    onDeletePhoto: (DevicePhoto) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val cardShape = remember { RoundedCornerShape(20.dp) }
    val cacheKey = remember(photo.uniqueKey, photo.dateModifiedSeconds) {
        cardCacheKey(photo)
    }
    val cachedBitmap = remember(cacheKey, isFastScrubbing) {
        if (isFastScrubbing) {
            GalleryImageLoader.getMemoryCachedBitmap(imageLoader, cacheKey)
        } else {
            null
        }
    }

    Card(
        shape = cardShape,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        modifier = modifier
            .then(
                if (isSelected) {
                    Modifier.border(2.5.dp, MaterialTheme.colorScheme.primary, cardShape)
                } else {
                    Modifier.border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f), cardShape)
                }
            )
            .combinedClickable(
                onClick = { onPhotoClick(index) },
                onLongClick = { onPhotoLongClick(photo.uniqueKey) }
            )
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(photo.aspectRatio.coerceIn(0.75f, 1.8f))
                    .background(
                        if (isFastScrubbing && cachedBitmap == null) {
                            MaterialTheme.colorScheme.surfaceContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        }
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
                } else {
                    val cardImageRequest = remember(cacheKey) {
                        buildCardImageRequest(context, photo, cacheKey)
                    }
                    AsyncImage(
                        model = cardImageRequest,
                        imageLoader = imageLoader,
                        contentDescription = photo.displayName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                if (photo.isVideo) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.58f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = stringResource(R.string.video_play),
                            tint = Color.White,
                            modifier = Modifier.size(30.dp)
                        )
                    }

                    VideoDurationBadge(
                        durationMs = photo.durationMs,
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(12.dp)
                    )
                } else if (photo.isGif) {
                    GifBadge(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(12.dp)
                    )
                }

                if (isSelectionMode) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(12.dp)
                    ) {
                        SelectionIndicatorBadge(isSelected = isSelected)
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = photo.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    val subtitle = remember(photo.dateModifiedSeconds, photo.width, photo.height, photo.bucketName) {
                        val dateLabel = ShareHelper.formatPhotoDate(photo.dateModifiedSeconds)
                        buildList {
                            if (dateLabel.isNotBlank()) add(dateLabel)
                            if (photo.width > 0 && photo.height > 0) add("${photo.width}×${photo.height}")
                            if (photo.bucketName.isNotBlank()) add(photo.bucketName)
                        }.joinToString(" • ")
                    }

                    if (subtitle.isNotBlank()) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledTonalIconButton(
                        onClick = { onDeletePhoto(photo) },
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.72f),
                            contentColor = MaterialTheme.colorScheme.onErrorContainer
                        ),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("card_delete_button_${photo.uniqueKey}")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Delete,
                            contentDescription = stringResource(R.string.action_delete)
                        )
                    }

                    FilledTonalButton(
                        onClick = { onSharePhoto(photo) },
                        shape = RoundedCornerShape(22.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("card_share_button_${photo.uniqueKey}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Share,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.action_share),
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }
        }
    }
}

private fun cardCacheKey(photo: DevicePhoto): String {
    return "card_${photo.uniqueKey}_${photo.dateModifiedSeconds}_640"
}

private fun buildCardImageRequest(
    context: Context,
    photo: DevicePhoto,
    cacheKey: String
): ImageRequest {
    val builder = ImageRequest.Builder(context)
        .data(photo.contentUri)
        .size(640, 640)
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FilmstripThumbnail(
    index: Int,
    photo: DevicePhoto,
    imageLoader: ImageLoader,
    isCurrent: Boolean,
    isSelectionMode: Boolean,
    isSelected: Boolean,
    onSelectIndex: (Int) -> Unit,
    onLongClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val shape = remember { RoundedCornerShape(12.dp) }
    val borderColor = when {
        isSelected -> MaterialTheme.colorScheme.primary
        isCurrent -> MaterialTheme.colorScheme.primary
        else -> Color.Transparent
    }

    val thumbRequest = remember(photo.uniqueKey, photo.dateModifiedSeconds, photo.isGif) {
        val key = "strip_${photo.uniqueKey}_${photo.dateModifiedSeconds}_180"
        val builder = ImageRequest.Builder(context)
            .data(photo.contentUri)
            .size(180, 180)
            .precision(Precision.INEXACT)
            .scale(Scale.FILL)
            .crossfade(false)
            .setParameter(GalleryImageLoader.PARAM_IS_VIDEO, photo.isVideo, null)
            .setParameter(GalleryImageLoader.PARAM_IS_GIF, photo.isGif, null)
        if (!photo.isGif) {
            builder
                .bitmapConfig(Bitmap.Config.RGB_565)
                .memoryCacheKey(key)
                .diskCacheKey(key)
                .setParameter(GalleryImageLoader.PARAM_IS_THUMBNAIL, true, null)
        }
        builder.build()
    }

    Box(
        modifier = modifier
            .size(width = if (isCurrent) 84.dp else 72.dp, height = 84.dp)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .border(
                width = if (isCurrent || isSelected) 2.5.dp else 0.dp,
                color = borderColor,
                shape = shape
            )
            .combinedClickable(
                onClick = {
                    if (isSelectionMode) {
                        onLongClick(photo.uniqueKey)
                    } else {
                        onSelectIndex(index)
                    }
                },
                onLongClick = { onLongClick(photo.uniqueKey) }
            )
    ) {
        AsyncImage(
            model = thumbRequest,
            imageLoader = imageLoader,
            contentDescription = photo.displayName,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )

        if (photo.isVideo) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(4.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color.Black.copy(alpha = 0.65f))
                    .padding(horizontal = 4.dp, vertical = 2.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = stringResource(R.string.video_badge_label),
                    tint = Color.White,
                    modifier = Modifier.size(12.dp)
                )
            }
        } else if (photo.isGif) {
            GifBadge(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(4.dp)
            )
        }

        if (isSelectionMode) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(4.dp)
            ) {
                SelectionIndicatorBadge(isSelected = isSelected)
            }
        }
    }
}
