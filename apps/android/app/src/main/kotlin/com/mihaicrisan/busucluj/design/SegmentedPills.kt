package com.mihaicrisan.busucluj.design

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp

/**
 * A segmented switch: equal pills on a grey track, the selected one filled in
 * [color]. Search's Lines | Stations.
 * [position] can drive the fill between segments (0 on the first, 1 on the
 * second, in between mid-swipe); it is read while drawing, so following a
 * pager redraws the switch without recomposing it.
 */
@Composable
fun <T> SegmentedPills(
    options: List<T>,
    selected: T,
    color: Color,
    label: @Composable (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    position: (() -> Float)? = null,
) {
    val shape = RoundedCornerShape(DS.Radii.pill)
    val selectedIndex = options.indexOf(selected).toFloat()
    val fillPosition = position ?: { selectedIndex }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(SegmentGap)
            .selectableGroup(),
    ) {
        Segments(options, label, MaterialTheme.colorScheme.onSurfaceVariant) { option ->
            Modifier.selectable(selected = option == selected, role = Role.Tab) { onSelect(option) }
        }
        // the fill and its labels, clipped to the fill, so they read across it mid-slide
        Segments(
            options = options,
            label = label,
            textColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier
                .matchParentSize()
                .clearAndSetSemantics {}
                .drawWithContent {
                    val gap = SegmentGap.toPx()
                    val width = (size.width - gap * (options.size - 1)) / options.size
                    val x = fillPosition().coerceIn(0f, options.lastIndex.toFloat()) * (width + gap)
                    val radius = CornerRadius(DS.Radii.pill.toPx())
                    drawRoundRect(color, Offset(x, 0f), Size(width, size.height), radius)
                    val fill = Path().apply { addRoundRect(RoundRect(x, 0f, x + width, size.height, radius)) }
                    clipPath(fill) { this@drawWithContent.drawContent() }
                },
        )
    }
}

private val SegmentGap = 3.dp

@Composable
private fun <T> Segments(
    options: List<T>,
    label: @Composable (T) -> String,
    textColor: Color,
    modifier: Modifier = Modifier,
    segment: (T) -> Modifier = { Modifier },
) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(SegmentGap)) {
        options.forEach { option ->
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(DS.Radii.pill))
                    .then(segment(option))
                    .padding(vertical = 7.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label(option),
                    color = textColor,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                )
            }
        }
    }
}
