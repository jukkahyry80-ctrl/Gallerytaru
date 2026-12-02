package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material.icons.rounded.ViewCarousel
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.PreviewMode

@Composable
fun PreviewModeSelector(
    selectedMode: PreviewMode,
    onModeSelected: (PreviewMode) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        PreviewModeChip(
            mode = PreviewMode.GRID,
            label = stringResource(R.string.preview_mode_grid),
            icon = Icons.Rounded.GridView,
            isSelected = selectedMode == PreviewMode.GRID,
            onClick = { onModeSelected(PreviewMode.GRID) },
            testTag = "preview_mode_grid"
        )
        PreviewModeChip(
            mode = PreviewMode.MOSAIC,
            label = stringResource(R.string.preview_mode_masonry),
            icon = Icons.Rounded.Dashboard,
            isSelected = selectedMode == PreviewMode.MOSAIC,
            onClick = { onModeSelected(PreviewMode.MOSAIC) },
            testTag = "preview_mode_mosaic"
        )
        PreviewModeChip(
            mode = PreviewMode.CARDS,
            label = stringResource(R.string.preview_mode_cards),
            icon = Icons.Rounded.ViewAgenda,
            isSelected = selectedMode == PreviewMode.CARDS,
            onClick = { onModeSelected(PreviewMode.CARDS) },
            testTag = "preview_mode_cards"
        )
        PreviewModeChip(
            mode = PreviewMode.FILMSTRIP,
            label = stringResource(R.string.preview_mode_filmstrip),
            icon = Icons.Rounded.ViewCarousel,
            isSelected = selectedMode == PreviewMode.FILMSTRIP,
            onClick = { onModeSelected(PreviewMode.FILMSTRIP) },
            testTag = "preview_mode_filmstrip"
        )
    }
}

@Composable
private fun PreviewModeChip(
    mode: PreviewMode,
    label: String,
    icon: ImageVector,
    isSelected: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    val containerColor by animateColorAsState(
        targetValue = if (isSelected) {
            MaterialTheme.colorScheme.onBackground
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "chip_bg_${mode.name}"
    )
    val contentColor by animateColorAsState(
        targetValue = if (isSelected) {
            MaterialTheme.colorScheme.background
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "chip_fg_${mode.name}"
    )
    val borderColor = if (isSelected) {
        Color.Transparent
    } else {
        MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)
    }

    Row(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(containerColor)
            .border(width = 1.dp, color = borderColor, shape = RoundedCornerShape(24.dp))
            .clickable(
                role = Role.Tab,
                onClick = onClick
            )
            .semantics { selected = isSelected }
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = contentColor
        )
    }
}
