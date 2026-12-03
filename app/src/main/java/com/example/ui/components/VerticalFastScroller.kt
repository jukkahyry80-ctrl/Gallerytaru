package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.UnfoldMore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.data.DevicePhoto
import com.example.util.ShareHelper
import kotlinx.coroutines.channels.Channel
import kotlin.math.roundToInt

@Composable
fun VerticalFastScroller(
    photos: List<DevicePhoto>,
    firstVisibleIndex: () -> Int,
    visibleCount: () -> Int,
    canScrollForward: () -> Boolean,
    canScrollBackward: () -> Boolean,
    onScrollToIndex: suspend (Int) -> Unit,
    bottomPadding: Dp,
    modifier: Modifier = Modifier
) {
    val isScrollable by remember(photos.size) {
        derivedStateOf {
            photos.isNotEmpty() && (canScrollForward() || canScrollBackward())
        }
    }

    if (!isScrollable) return

    val density = LocalDensity.current

    var isDragging by remember { mutableStateOf(false) }
    val dragFractionState = remember { mutableFloatStateOf(0f) }
    val dragVisibleCountState = remember { mutableIntStateOf(1) }
    val lastRequestedIndexState = remember { mutableIntStateOf(-1) }
    val scrollChannel = remember { Channel<Int>(Channel.CONFLATED) }

    // Coalesce rapid drag events to at most one scrollToItem per vsync frame
    LaunchedEffect(scrollChannel) {
        for (targetIndex in scrollChannel) {
            onScrollToIndex(targetIndex)
            withFrameNanos { }
        }
    }

    val listFractionState = remember(photos.size) {
        derivedStateOf {
            val total = photos.size
            val visible = visibleCount().coerceAtLeast(1)
            val maxFirst = (total - visible).coerceAtLeast(1)
            when {
                !canScrollBackward() -> 0f
                !canScrollForward() -> 1f
                else -> (firstVisibleIndex().toFloat() / maxFirst.toFloat()).coerceIn(0f, 1f)
            }
        }
    }

    // Only compute date/position strings while dragging so normal scroll does zero formatting work
    val currentBubbleLabels by remember(photos) {
        derivedStateOf {
            if (!isDragging || photos.isEmpty()) {
                "" to ""
            } else {
                val total = photos.size
                val index = (dragFractionState.floatValue * (total - 1))
                    .roundToInt()
                    .coerceIn(0, total - 1)
                val dateLabel = ShareHelper.formatPhotoDate(photos[index].dateModifiedSeconds)
                val posLabel = "${index + 1} / $total"
                dateLabel to posLabel
            }
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .padding(top = 12.dp, bottom = bottomPadding + 16.dp, end = 6.dp),
        contentAlignment = Alignment.TopEnd
    ) {
        val trackHeightPx = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)
        val thumbHeightDp = 60.dp
        val thumbHeightPx = with(density) { thumbHeightDp.toPx() }
        val usableTravelPx = (trackHeightPx - thumbHeightPx).coerceAtLeast(1f)

        val handleWidth by animateDpAsState(
            targetValue = if (isDragging) 36.dp else 30.dp,
            label = "fast_scroll_handle_width"
        )
        val handleColor by animateColorAsState(
            targetValue = if (isDragging) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.surface
            },
            label = "fast_scroll_handle_color"
        )
        val iconTint by animateColorAsState(
            targetValue = if (isDragging) {
                MaterialTheme.colorScheme.onPrimary
            } else {
                MaterialTheme.colorScheme.primary
            },
            label = "fast_scroll_icon_tint"
        )

        fun scrollToFraction(fraction: Float, stableVisibleCount: Int) {
            val clamped = fraction.coerceIn(0f, 1f)
            dragFractionState.floatValue = clamped
            val total = photos.size
            if (total <= 1) return
            val maxFirst = (total - stableVisibleCount.coerceAtLeast(1)).coerceAtLeast(1)
            val target = if (clamped >= 0.995f) {
                total - 1
            } else {
                (clamped * maxFirst).roundToInt().coerceIn(0, total - 1)
            }
            if (target != lastRequestedIndexState.intValue) {
                lastRequestedIndexState.intValue = target
                scrollChannel.trySend(target)
            }
        }

        // Visible vertical rail track
        Box(
            modifier = Modifier
                .padding(end = 13.dp)
                .width(4.dp)
                .fillMaxHeight()
                .clip(RoundedCornerShape(2.dp))
                .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
        )

        // Interactive 48dp touch strip along the right edge
        Box(
            modifier = Modifier
                .width(48.dp)
                .fillMaxHeight()
                .pointerInput(photos.size, usableTravelPx) {
                    detectTapGestures { tapOffset ->
                        val fraction = ((tapOffset.y - thumbHeightPx / 2f) / usableTravelPx)
                            .coerceIn(0f, 1f)
                        lastRequestedIndexState.intValue = -1
                        scrollToFraction(fraction, visibleCount().coerceAtLeast(1))
                    }
                }
                .pointerInput(photos.size, usableTravelPx) {
                    detectVerticalDragGestures(
                        onDragStart = { startOffset ->
                            dragVisibleCountState.intValue = visibleCount().coerceAtLeast(1)
                            lastRequestedIndexState.intValue = -1
                            isDragging = true
                            val fraction = ((startOffset.y - thumbHeightPx / 2f) / usableTravelPx)
                                .coerceIn(0f, 1f)
                            scrollToFraction(fraction, dragVisibleCountState.intValue)
                        },
                        onVerticalDrag = { change, _ ->
                            change.consume()
                            val fraction = ((change.position.y - thumbHeightPx / 2f) / usableTravelPx)
                                .coerceIn(0f, 1f)
                            scrollToFraction(fraction, dragVisibleCountState.intValue)
                        },
                        onDragEnd = {
                            isDragging = false
                            lastRequestedIndexState.intValue = -1
                        },
                        onDragCancel = {
                            isDragging = false
                            lastRequestedIndexState.intValue = -1
                        }
                    )
                }
                .testTag("gallery_fast_scroll_track")
        )

        // Floating date/index bubble + tactile pill handle
        // Offset is read in the layout phase so scrolling never triggers recomposition!
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.offset {
                val fraction = if (isDragging) {
                    dragFractionState.floatValue
                } else {
                    listFractionState.value
                }
                IntOffset(x = 0, y = (fraction * usableTravelPx).roundToInt())
            }
        ) {
            val (currentDateLabel, currentPositionLabel) = currentBubbleLabels
            AnimatedVisibility(
                visible = isDragging && (currentDateLabel.isNotBlank() || currentPositionLabel.isNotBlank()),
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.onBackground,
                    tonalElevation = 4.dp,
                    shadowElevation = 6.dp,
                    modifier = Modifier.padding(end = 10.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.End
                    ) {
                        if (currentDateLabel.isNotBlank()) {
                            Text(
                                text = currentDateLabel,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.background
                            )
                        }
                        if (currentPositionLabel.isNotBlank()) {
                            Text(
                                text = currentPositionLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.background.copy(alpha = 0.78f)
                            )
                        }
                    }
                }
            }

            Box(
                modifier = Modifier
                    .size(width = handleWidth, height = thumbHeightDp)
                    .shadow(
                        elevation = if (isDragging) 8.dp else 4.dp,
                        shape = RoundedCornerShape(18.dp)
                    )
                    .clip(RoundedCornerShape(18.dp))
                    .background(handleColor)
                    .border(
                        width = 1.5.dp,
                        color = if (isDragging) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                        shape = RoundedCornerShape(18.dp)
                    )
                    .testTag("gallery_fast_scroll_handle"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.UnfoldMore,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}
