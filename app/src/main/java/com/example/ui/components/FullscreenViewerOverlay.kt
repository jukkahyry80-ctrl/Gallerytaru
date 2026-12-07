package com.example.ui.components

import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Precision
import com.example.R
import com.example.data.DevicePhoto
import com.example.ui.theme.ViewerBackdrop
import com.example.util.GalleryImageLoader
import com.example.util.ShareHelper
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FullscreenViewerOverlay(
    photos: List<DevicePhoto>,
    initialIndex: Int,
    showDetailsSheet: Boolean,
    onToggleDetails: (Boolean) -> Unit,
    onSharePhoto: (DevicePhoto) -> Unit,
    onDeletePhoto: (DevicePhoto) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (photos.isEmpty()) return

    BackHandler(onBack = onDismiss)

    val safeInitial = initialIndex.coerceIn(0, photos.lastIndex)
    val pagerState = rememberPagerState(
        initialPage = safeInitial,
        pageCount = { photos.size }
    )
    var chromeVisible by remember { mutableStateOf(true) }
    val currentPhoto = photos[pagerState.currentPage.coerceIn(0, photos.lastIndex)]

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ViewerBackdrop)
            .testTag("fullscreen_viewer")
    ) {
        HorizontalPager(
            state = pagerState,
            key = { index -> photos.getOrNull(index)?.uniqueKey ?: index },
            modifier = Modifier.fillMaxSize()
        ) { pageIndex ->
            val media = photos[pageIndex]
            if (media.isVideo) {
                VideoPlayerPage(
                    media = media,
                    isActivePage = pagerState.currentPage == pageIndex,
                    chromeVisible = chromeVisible,
                    onTap = { chromeVisible = !chromeVisible }
                )
            } else {
                ZoomablePhotoPage(
                    photo = media,
                    onTap = { chromeVisible = !chromeVisible }
                )
            }
        }

        // Top bar chrome
        AnimatedVisibility(
            visible = chromeVisible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = 0.72f),
                                Color.Transparent
                            )
                        )
                    )
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(
                    onClick = onDismiss,
                    colors = IconButtonDefaults.iconButtonColors(
                        containerColor = Color.Black.copy(alpha = 0.35f),
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("viewer_close_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.action_close)
                    )
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = currentPhoto.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val dateLabel = ShareHelper.formatPhotoDateTime(currentPhoto.dateModifiedSeconds)
                    if (dateLabel.isNotBlank()) {
                        Text(
                            text = dateLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White.copy(alpha = 0.78f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                IconButton(
                    onClick = { onToggleDetails(true) },
                    colors = IconButtonDefaults.iconButtonColors(
                        containerColor = Color.Black.copy(alpha = 0.35f),
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("viewer_info_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Info,
                        contentDescription = stringResource(R.string.action_info)
                    )
                }
            }
        }

        // Bottom share bar chrome
        AnimatedVisibility(
            visible = chromeVisible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.78f)
                            )
                        )
                    )
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp, vertical = 20.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "${pagerState.currentPage + 1} / ${photos.size}",
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White.copy(alpha = 0.85f)
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        FilledTonalIconButton(
                            onClick = { onDeletePhoto(currentPhoto) },
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.92f),
                                contentColor = MaterialTheme.colorScheme.onErrorContainer
                            ),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("viewer_delete_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Delete,
                                contentDescription = stringResource(R.string.action_delete)
                            )
                        }

                        Button(
                            onClick = { onSharePhoto(currentPhoto) },
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("viewer_share_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Share,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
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

    if (showDetailsSheet) {
        val context = LocalContext.current
        ModalBottomSheet(
            onDismissRequest = { onToggleDetails(false) },
            contentWindowInsets = { WindowInsets(0) }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = stringResource(R.string.action_info),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))

                DetailRow(
                    label = stringResource(R.string.detail_filename),
                    value = currentPhoto.displayName
                )
                DetailRow(
                    label = stringResource(R.string.detail_type),
                    value = stringResource(
                        when {
                            currentPhoto.isVideo -> R.string.detail_type_video
                            currentPhoto.isGif -> R.string.detail_type_gif
                            else -> R.string.detail_type_photo
                        }
                    )
                )
                if (currentPhoto.isVideo && currentPhoto.durationMs > 0L) {
                    DetailRow(
                        label = stringResource(R.string.detail_duration),
                        value = ShareHelper.formatDuration(currentPhoto.durationMs)
                    )
                }
                if (currentPhoto.width > 0 && currentPhoto.height > 0) {
                    DetailRow(
                        label = stringResource(R.string.detail_dimensions),
                        value = "${currentPhoto.width} × ${currentPhoto.height} px"
                    )
                }
                val formattedSize = ShareHelper.formatFileSize(context, currentPhoto.sizeBytes)
                if (formattedSize.isNotBlank()) {
                    DetailRow(
                        label = stringResource(R.string.detail_size),
                        value = formattedSize
                    )
                }
                val formattedDate = ShareHelper.formatPhotoDateTime(currentPhoto.dateModifiedSeconds)
                if (formattedDate.isNotBlank()) {
                    DetailRow(
                        label = stringResource(R.string.detail_date),
                        value = formattedDate
                    )
                }
                if (currentPhoto.bucketName.isNotBlank()) {
                    DetailRow(
                        label = stringResource(R.string.detail_folder),
                        value = currentPhoto.bucketName
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun VideoPlayerPage(
    media: DevicePhoto,
    isActivePage: Boolean,
    chromeVisible: Boolean,
    onTap: () -> Unit
) {
    var videoViewRef by remember { mutableStateOf<VideoView?>(null) }
    var isPlaying by remember(media.uniqueKey) { mutableStateOf(false) }
    var isPrepared by remember(media.uniqueKey) { mutableStateOf(false) }
    var durationMs by remember(media.uniqueKey) { mutableLongStateOf(media.durationMs) }
    var positionMs by remember(media.uniqueKey) { mutableLongStateOf(0L) }

    LaunchedEffect(isActivePage) {
        val view = videoViewRef
        if (!isActivePage && view != null && view.isPlaying) {
            view.pause()
            isPlaying = false
        }
    }

    LaunchedEffect(isPlaying, isActivePage) {
        while (isPlaying && isActivePage) {
            val view = videoViewRef
            if (view != null) {
                positionMs = view.currentPosition.toLong()
                if (view.duration > 0) {
                    durationMs = view.duration.toLong()
                }
                if (!view.isPlaying) {
                    isPlaying = false
                }
            }
            delay(250L)
        }
    }

    DisposableEffect(media.uniqueKey) {
        onDispose {
            runCatching { videoViewRef?.stopPlayback() }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onTap
            ),
        contentAlignment = Alignment.Center
    ) {
        AndroidView(
            factory = { ctx ->
                VideoView(ctx).apply {
                    setVideoURI(media.contentUri)
                    setOnPreparedListener { mp ->
                        isPrepared = true
                        durationMs = mp.duration.toLong().coerceAtLeast(media.durationMs)
                        mp.isLooping = false
                        if (isActivePage) {
                            start()
                            isPlaying = true
                        } else {
                            seekTo(1)
                        }
                    }
                    setOnCompletionListener {
                        isPlaying = false
                        positionMs = durationMs
                    }
                    videoViewRef = this
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        AnimatedVisibility(
            visible = chromeVisible || !isPlaying,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.58f))
                    .clickable {
                        val view = videoViewRef ?: return@clickable
                        if (!isPrepared) return@clickable
                        if (view.isPlaying) {
                            view.pause()
                            isPlaying = false
                        } else {
                            if (positionMs >= durationMs && durationMs > 0L) {
                                view.seekTo(0)
                                positionMs = 0L
                            }
                            view.start()
                            isPlaying = true
                        }
                    }
                    .testTag("video_play_pause_button"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = stringResource(
                        if (isPlaying) R.string.video_pause else R.string.video_play
                    ),
                    tint = Color.White,
                    modifier = Modifier.size(40.dp)
                )
            }
        }

        if (chromeVisible && durationMs > 0L) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(start = 20.dp, end = 20.dp, bottom = 78.dp)
                    .fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = ShareHelper.formatDuration(positionMs).ifBlank { "0:00" },
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White
                )
                Slider(
                    value = positionMs.coerceIn(0L, durationMs).toFloat(),
                    onValueChange = { newValue ->
                        val target = newValue.toLong()
                        positionMs = target
                        videoViewRef?.seekTo(target.toInt())
                    },
                    valueRange = 0f..durationMs.toFloat().coerceAtLeast(1f),
                    colors = SliderDefaults.colors(
                        thumbColor = MaterialTheme.colorScheme.primary,
                        activeTrackColor = MaterialTheme.colorScheme.primary,
                        inactiveTrackColor = Color.White.copy(alpha = 0.35f)
                    ),
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = ShareHelper.formatDuration(durationMs),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White
                )
            }
        }
    }
}

@Composable
private fun ZoomablePhotoPage(
    photo: DevicePhoto,
    onTap: () -> Unit
) {
    val context = LocalContext.current
    val imageLoader = remember(context) { GalleryImageLoader.get(context) }
    val imageRequest = remember(photo.uniqueKey, photo.dateModifiedSeconds, photo.isGif) {
        ImageRequest.Builder(context)
            .data(photo.contentUri)
            .size(1920, 1920)
            .precision(Precision.INEXACT)
            .crossfade(false)
            .setParameter(GalleryImageLoader.PARAM_IS_VIDEO, photo.isVideo, null)
            .setParameter(GalleryImageLoader.PARAM_IS_GIF, photo.isGif, null)
            .build()
    }
    var scale by remember(photo.uniqueKey) { mutableFloatStateOf(1f) }
    var offset by remember(photo.uniqueKey) { mutableStateOf(Offset.Zero) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(photo.uniqueKey) {
                detectTapGestures(
                    onTap = { onTap() },
                    onDoubleTap = {
                        if (scale > 1.05f) {
                            scale = 1f
                            offset = Offset.Zero
                        } else {
                            scale = 2.5f
                        }
                    }
                )
            }
            .pointerInput(photo.uniqueKey) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        val zoomChange = event.calculateZoom()
                        val panChange = event.calculatePan()
                        val pointerCount = event.changes.count { it.pressed }

                        if (pointerCount > 1 || scale > 1.01f) {
                            val newScale = (scale * zoomChange).coerceIn(1f, 4f)
                            scale = newScale
                            if (newScale > 1.01f) {
                                val maxOffsetX = (size.width * (newScale - 1f)) / 2f
                                val maxOffsetY = (size.height * (newScale - 1f)) / 2f
                                offset = Offset(
                                    x = (offset.x + panChange.x).coerceIn(-maxOffsetX, maxOffsetX),
                                    y = (offset.y + panChange.y).coerceIn(-maxOffsetY, maxOffsetY)
                                )
                            } else {
                                offset = Offset.Zero
                            }
                            event.changes.forEach { change ->
                                if (change.positionChanged()) {
                                    change.consume()
                                }
                            }
                        }
                    } while (event.changes.any { it.pressed })
                }
            },
        contentAlignment = Alignment.Center
    ) {
        AsyncImage(
            model = imageRequest,
            imageLoader = imageLoader,
            contentDescription = photo.displayName,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = offset.x
                    translationY = offset.y
                }
        )
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(0.38f)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(0.62f)
        )
    }
}
