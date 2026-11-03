package com.mihaicrisan.busucluj.design

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mihaicrisan.busucluj.R
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

/**
 * A neutral grey circle around a glyph, like the sheets' close button: the
 * glyph carries the colour, so a line's actions wear the line colour and the
 * favourite's yellow never sits on it.
 */
@Composable
fun CircleButton(
    onClick: () -> Unit,
    contentDescription: String,
    modifier: Modifier = Modifier,
    contentColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    content: @Composable () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    FilledTonalIconButton(
        onClick = {
            haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
            onClick()
        },
        modifier = modifier.semantics { this.contentDescription = contentDescription },
        colors = IconButtonDefaults.filledTonalIconButtonColors(
            containerColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f),
            contentColor = contentColor,
        ),
        content = content,
    )
}

/** The favourite toggle as a [CircleButton]: outlined in [outline] when off, filled yellow when on. */
@Composable
fun FavoriteStarButton(
    isFavorite: Boolean,
    outline: Color,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    CircleButton(
        onClick = onToggle,
        contentDescription = stringResource(
            if (isFavorite) R.string.sheet_remove_favourite else R.string.sheet_add_favourite,
        ),
        modifier = modifier,
    ) {
        FavoriteStarGlyph(isFavorite = isFavorite, outline = outline)
    }
}

/** A rounded star, outlined in [outline] when off and filled yellow when on. Same geometry as iOS's `RoundedStar`. */
@Composable
fun FavoriteStarGlyph(isFavorite: Boolean, outline: Color, modifier: Modifier = Modifier, size: Dp = 20.dp) {
    val fill by animateColorAsState(
        if (isFavorite) Busu.colors.favorite else Color.Transparent,
        DS.Motion.snappy(),
        label = "favourite fill",
    )
    val stroke by animateColorAsState(
        if (isFavorite) Busu.colors.favorite else outline,
        DS.Motion.snappy(),
        label = "favourite outline",
    )
    Canvas(modifier.size(size)) {
        val star = roundedStarPath(this.size)
        drawPath(star, fill)
        drawPath(star, stroke, style = Stroke(width = 1.75.dp.toPx(), join = StrokeJoin.Round))
    }
}

/** Five-point star with softly rounded points and corners, centred in [size]. */
fun roundedStarPath(size: Size): Path {
    // the star spans 2·sin72° = 1.902 radii across and 1 + cos36° = 1.809 tall
    val radius = min(size.width / 1.902f, size.height / 1.809f)
    val center = Offset(size.width / 2, size.height / 2 + radius * 0.0955f)
    val vertices = List(10) { index ->
        val distance = if (index % 2 == 0) radius else radius * 0.5f
        val angle = index * PI / 5 - PI / 2
        center + Offset((distance * cos(angle)).toFloat(), (distance * sin(angle)).toFloat())
    }

    fun Offset.toward(end: Offset, distance: Float): Offset {
        val delta = end - this
        return this + delta * (distance / hypot(delta.x, delta.y))
    }

    return Path().apply {
        vertices.forEachIndexed { index, vertex ->
            val cut = radius * if (index % 2 == 0) 0.28f else 0.07f
            val entry = vertex.toward(vertices[(index + 9) % 10], cut)
            val exit = vertex.toward(vertices[(index + 1) % 10], cut)
            if (index == 0) moveTo(entry.x, entry.y) else lineTo(entry.x, entry.y)
            quadraticTo(vertex.x, vertex.y, exit.x, exit.y)
        }
        close()
    }
}

@PreviewLightDark
@Composable
private fun FavoriteStarButtonPreview() {
    BusuTheme {
        var isFavorite by remember { mutableStateOf(false) }
        Row(
            modifier = Modifier.background(Busu.colors.screen).padding(DS.Space.l),
            horizontalArrangement = Arrangement.spacedBy(DS.Space.l),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FavoriteStarButton(isFavorite, Busu.colors.trolleybus, onToggle = { isFavorite = !isFavorite })
            FavoriteStarButton(isFavorite = true, outline = Busu.colors.trolleybus, onToggle = {})
        }
    }
}
