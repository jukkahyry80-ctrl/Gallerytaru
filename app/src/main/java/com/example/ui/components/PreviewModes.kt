package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.ExperimentalFoundationApi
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed as gridItemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.itemsIndexed as listItemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.itemsIndexed as staggeredItemsIndexed
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.rounded.Check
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.data.DevicePhoto
import com.example.util.GalleryImageLoader
import com.example.util.ShareHelper

@Composable
fun GridGalleryView(
    photos: List<DevicePhoto>,
    isSelectionMode: Boolean,
    selectedPhotoKeys: Set<String>,
    bottomPadding: androidx.compose.ui.unit.Dp,
    onPhotoClick: (Int) -> Unit,
    onPhotoLongClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val gridState = rememberLazyGridState()
    val hasScroll = gridState.canScrollForward || gridState.canScrollBackward

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val columns = when {
            maxWidth >= 840.dp -> 5
            maxWidth >= 600.dp -> 4
            else -> 3
        }

        LazyVerticalGrid(
            state = gridState,
            columns = GridCells.Fixed(columns),
            contentPadding = PaddingValues(
                start = 12.dp,
                end = if (hasScroll) 38.dp else 12.dp,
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
                key = { _, photo -> photo.uniqueKey }
            ) { index, photo ->
                val isSelected = photo.uniqueKey in selectedPhotoKeys
                PhotoThumbnailTile(
                    photo = photo,
                    aspectRatio = 1f,
                    isSelectionMode = isSelectionMode,
                    isSelected = isSelected,
                    onClick = { onPhotoClick(index) },
                    onLongClick = { onPhotoLongClick(photo.uniqueKey) },
                    modifier = Modifier.testTag("grid_photo_$index")
                )
            }
        }

        VerticalFastScroller(
            photos = photos,
            firstVisibleIndex = { gridState.firstVisibleItemIndex },
            visibleCount = { gridState.layoutInfo.visibleItemsInfo.size },
            canScrollForward = { gridState.canScrollForward },
            canScrollBackward = { gridState.canScrollBackward },
            onScrollToIndex = { index -> gridState.scrollToItem(index) },
            bottomPadding = bottomPadding
        )
    }
}

@Composable
fun MosaicGalleryView(
    photos: List<DevicePhoto>,
    isSelectionMode: Boolean,
    selectedPhotoKeys: Set<String>,
    bottomPadding: androidx.compose.ui.unit.Dp,
    onPhotoClick: (Int) -> Unit,
    onPhotoLongClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val staggeredState = rememberLazyStaggeredGridState()
    val hasScroll = staggeredState.canScrollForward || staggeredState.canScrollBackward

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val columns = when {
            maxWidth >= 840.dp -> 4
            maxWidth >= 600.dp -> 3
            else -> 2
        }

        LazyVerticalStaggeredGrid(
            state = staggeredState,
            columns = StaggeredGridCells.Fixed(columns),
            contentPadding = PaddingValues(
                start = 14.dp,
                end = if (hasScroll) 40.dp else 14.dp,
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
                key = { _, photo -> photo.uniqueKey }
            ) { index, photo ->
                val isSelected = photo.uniqueKey in selectedPhotoKeys
                PhotoThumbnailTile(
                    photo = photo,
                    aspectRatio = photo.aspectRatio,
                    isSelectionMode = isSelectionMode,
                    isSelected = isSelected,
                    cornerRadius = 14.dp,
                    onClick = { onPhotoClick(index) },
                    onLongClick = { onPhotoLongClick(photo.uniqueKey) },
                    modifier = Modifier.testTag("mosaic_photo_$index")
                )
            }
        }

        VerticalFastScroller(
            photos = photos,
            firstVisibleIndex = { staggeredState.firstVisibleItemIndex },
            visibleCount = { staggeredState.layoutInfo.visibleItemsInfo.size },
            canScrollForward = { staggeredState.canScrollForward },
            canScrollBackward = { staggeredState.canScrollBackward },
            onScrollToIndex = { index -> staggeredState.scrollToItem(index) },
            bottomPadding = bottomPadding
        )
    }
}

@Composable
fun CardsGalleryView(
    photos: List<DevicePhoto>,
    isSelectionMode: Boolean,
    selectedPhotoKeys: Set<String>,
    bottomPadding: androidx.compose.ui.unit.Dp,
    onPhotoClick: (Int) -> Unit,
    onPhotoLongClick: (String) -> Unit,
    onSharePhoto: (DevicePhoto) -> Unit,
    onDeletePhoto: (DevicePhoto) -> Unit,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()
    val hasScroll = listState.canScrollForward || listState.canScrollBackward

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(
                start = 16.dp,
                end = if (hasScroll) 42.dp else 16.dp,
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
                key = { _, photo -> photo.uniqueKey }
            ) { index, photo ->
                val isSelected = photo.uniqueKey in selectedPhotoKeys
                PhotoFeedCard(
                    photo = photo,
                    isSelectionMode = isSelectionMode,
                    isSelected = isSelected,
                    onClick = { onPhotoClick(index) },
                    onLongClick = { onPhotoLongClick(photo.uniqueKey) },
                    onShareClick = { onSharePhoto(photo) },
                    onDeleteClick = { onDeletePhoto(photo) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 620.dp)
                        .testTag("card_photo_$index")
                )
            }
        }

        VerticalFastScroller(
            photos = photos,
            firstVisibleIndex = { listState.firstVisibleItemIndex },
            visibleCount = { listState.layoutInfo.visibleItemsInfo.size },
            canScrollForward = { listState.canScrollForward },
            canScrollBackward = { listState.canScrollBackward },
            onScrollToIndex = { index -> listState.scrollToItem(index) },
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
    bottomPadding: androidx.compose.ui.unit.Dp,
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
                            model = ImageRequest.Builder(context)
                                .data(activePhoto.contentUri)
                                .crossfade(true)
                                .build(),
                            imageLoader = GalleryImageLoader.get(context),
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
                        }

                        // Subtle bottom gradient scrim with title & Share CTA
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
                                    val dateText = ShareHelper.formatPhotoDate(activePhoto.dateModifiedSeconds)
                                    val durationText = ShareHelper.formatDuration(activePhoto.durationMs)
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
                    key = { _, photo -> photo.uniqueKey }
                ) { index, photo ->
                    val isCurrent = index == safeIndex
                    val isSelected = photo.uniqueKey in selectedPhotoKeys
                    FilmstripThumbnail(
                        photo = photo,
                        isCurrent = isCurrent,
                        isSelectionMode = isSelectionMode,
                        isSelected = isSelected,
                        onClick = {
                            if (isSelectionMode) {
                                onPhotoLongClick(photo.uniqueKey)
                            } else {
                                onSelectFilmstripIndex(index)
                            }
                        },
                        onLongClick = { onPhotoLongClick(photo.uniqueKey) },
                        modifier = Modifier.testTag("filmstrip_thumb_$index")
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PhotoThumbnailTile(
    photo: DevicePhoto,
    aspectRatio: Float,
    isSelectionMode: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    cornerRadius: androidx.compose.ui.unit.Dp = 6.dp
) {
    val context = LocalContext.current
    val shape = RoundedCornerShape(cornerRadius)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(aspectRatio)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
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
                onClick = onClick,
                onLongClick = onLongClick
            )
    ) {
        AsyncImage(
            model = ImageRequest.Builder(context)
                .data(photo.contentUri)
                .crossfade(true)
                .build(),
            imageLoader = GalleryImageLoader.get(context),
            contentDescription = photo.displayName,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )

        if (photo.isVideo) {
            VideoDurationBadge(
                durationMs = photo.durationMs,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(6.dp)
            )
        }

        AnimatedVisibility(
            visible = isSelectionMode,
            enter = fadeIn() + scaleIn(),
            exit = fadeOut() + scaleOut(),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(8.dp)
        ) {
            SelectionIndicatorBadge(isSelected = isSelected)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PhotoFeedCard(
    photo: DevicePhoto,
    isSelectionMode: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onShareClick: () -> Unit,
    onDeleteClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val cardShape = RoundedCornerShape(20.dp)

    Card(
        shape = cardShape,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = modifier
            .then(
                if (isSelected) {
                    Modifier.border(2.5.dp, MaterialTheme.colorScheme.primary, cardShape)
                } else {
                    Modifier.border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f), cardShape)
                }
            )
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(photo.aspectRatio.coerceIn(0.75f, 1.8f))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            ) {
                AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(photo.contentUri)
                        .crossfade(true)
                        .build(),
                    imageLoader = GalleryImageLoader.get(context),
                    contentDescription = photo.displayName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )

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
                }

                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(12.dp)
                ) {
                    androidx.compose.animation.AnimatedVisibility(
                        visible = isSelectionMode,
                        enter = fadeIn() + scaleIn(),
                        exit = fadeOut() + scaleOut()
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
                    val dateLabel = ShareHelper.formatPhotoDate(photo.dateModifiedSeconds)
                    val subtitle = buildList {
                        if (dateLabel.isNotBlank()) add(dateLabel)
                        if (photo.width > 0 && photo.height > 0) add("${photo.width}×${photo.height}")
                        if (photo.bucketName.isNotBlank()) add(photo.bucketName)
                    }.joinToString(" • ")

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
                        onClick = onDeleteClick,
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
                        onClick = onShareClick,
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FilmstripThumbnail(
    photo: DevicePhoto,
    isCurrent: Boolean,
    isSelectionMode: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val shape = RoundedCornerShape(12.dp)
    val borderColor = when {
        isSelected -> MaterialTheme.colorScheme.primary
        isCurrent -> MaterialTheme.colorScheme.primary
        else -> Color.Transparent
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
                onClick = onClick,
                onLongClick = onLongClick
            )
    ) {
        AsyncImage(
            model = ImageRequest.Builder(context)
                .data(photo.contentUri)
                .crossfade(true)
                .build(),
            imageLoader = GalleryImageLoader.get(context),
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

@Composable
private fun VideoDurationBadge(
    durationMs: Long,
    modifier: Modifier = Modifier
) {
    val durationText = ShareHelper.formatDuration(durationMs)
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
private fun SelectionIndicatorBadge(isSelected: Boolean) {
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
