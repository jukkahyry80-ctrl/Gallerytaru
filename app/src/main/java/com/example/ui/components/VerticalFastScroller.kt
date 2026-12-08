package com.example.ui.components

import android.os.SystemClock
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun VerticalFastScroller(
    photos: List<DevicePhoto>,
    scrollFraction: () -> Float,
    canScrollForward: () -> Boolean,
    canScrollBackward: () -> Boolean,
    onScrollToFraction: suspend (Float) -> Unit,
    onScrubbingChange: (Boolean) -> Unit,
    bottomPadding: Dp,
    modifier: Modifier = Modifier,
    photoIndexForFraction: ((Float) -> Int)? = null
) {
    val isScrollable by remember(photos.size) {
        derivedStateOf {
            photos.isNotEmpty() && (canScrollForward() || canScrollBackward())
        }
    }

    if (!isScrollable) {
        LaunchedEffect(Unit) {
            onScrubbingChange(false)
        }
        return
    }

    val density = LocalDensity.current
    val coroutineScope = rememberCoroutineScope()

    var isDragging by remember { mutableStateOf(false) }
    var isActivelyScrubbing by remember { mutableStateOf(false) }
    var lastMoveTimestampMs by remember { mutableLongStateOf(0L) }
    val dragFractionState = remember { mutableFloatStateOf(0f) }
    val dragGenerationState = remember { mutableIntStateOf(0) }

    DisposableEffect(Unit) {
        onDispose { onScrubbingChange(false) }
    }

    LaunchedEffect(isActivelyScrubbing) {
        onScrubbingChange(isActivelyScrubbing)
    }

    // Pause-to-peek: if user holds handle still for 160ms, clear scrubbing state so thumbnails load
    LaunchedEffect(isDragging, lastMoveTimestampMs) {
        if (!isDragging) {
            isActivelyScrubbing = false
        } else {
            delay(160L)
            isActivelyScrubbing = false
        }
    }

    // Apply handle drag scroll once per vsync frame with zero channel queuing lag
    LaunchedEffect(isDragging) {
        if (!isDragging) return@LaunchedEffect
        var lastProcessedGen = -1
        while (isDragging) {
            val gen = dragGenerationState.intValue
            if (gen != lastProcessedGen) {
                lastProcessedGen = gen
                onScrollToFraction(dragFractionState.floatValue)
            }
            withFrameNanos { }
        }
    }

    val listFractionState = remember(photos.size) {
        derivedStateOf {
            when {
                !canScrollBackward() -> 0f
                !canScrollForward() -> 1f
                else -> scrollFraction().coerceIn(0f, 1f)
            }
        }
    }

    // Only compute date/position strings while dragging so normal scroll does zero formatting work
    val currentBubbleLabels by remember(photos, photoIndexForFraction) {
        derivedStateOf {
            if (!isDragging || photos.isEmpty()) {
                "" to ""
            } else {
                val total = photos.size
                val fraction = dragFractionState.floatValue
                val index = (photoIndexForFraction?.invoke(fraction)
                    ?: (fraction * (total - 1)).roundToInt())
                    .coerceIn(0, total - 1)
                val dateLabel = ShareHelper.formatPhotoDate(photos[index].displayDateSeconds)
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

        fun updateDragFraction(fraction: Float) {
            val clamped = fraction.coerceIn(0f, 1f)
            val prev = dragFractionState.floatValue
            dragFractionState.floatValue = clamped
            dragGenerationState.intValue++
            if (abs(clamped - prev) > 0.0005f || !isActivelyScrubbing) {
                isActivelyScrubbing = true
                lastMoveTimestampMs = SystemClock.uptimeMillis()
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
                        dragFractionState.floatValue = fraction
                        coroutineScope.launch {
                            onScrollToFraction(fraction)
                        }
                    }
                }
                .pointerInput(photos.size, usableTravelPx) {
                    detectVerticalDragGestures(
                        onDragStart = { startOffset ->
                            val fraction = ((startOffset.y - thumbHeightPx / 2f) / usableTravelPx)
                                .coerceIn(0f, 1f)
                            dragFractionState.floatValue = fraction
                            dragGenerationState.intValue++
                            isDragging = true
                            isActivelyScrubbing = true
                            lastMoveTimestampMs = SystemClock.uptimeMillis()
                        },
                        onVerticalDrag = { change, _ ->
                            change.consume()
                            val fraction = ((change.position.y - thumbHeightPx / 2f) / usableTravelPx)
                                .coerceIn(0f, 1f)
                            updateDragFraction(fraction)
                        },
                        onDragEnd = {
                            val settledFraction = dragFractionState.floatValue
                            isActivelyScrubbing = false
                            coroutineScope.launch {
                                onScrollToFraction(settledFraction)
                                isDragging = false
                            }
                        },
                        onDragCancel = {
                            isActivelyScrubbing = false
                            isDragging = false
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
