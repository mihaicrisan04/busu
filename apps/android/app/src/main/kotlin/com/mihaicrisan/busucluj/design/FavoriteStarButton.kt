package com.mihaicrisan.busucluj.design

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.unit.dp
import com.mihaicrisan.busucluj.R
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

/**
 * Favourite toggle: a rounded star, outlined when off and filled yellow when on.
 * Same geometry as iOS's `RoundedStar`.
 */
@Composable
fun FavoriteStarButton(isFavorite: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    val haptics = LocalHapticFeedback.current
    val description = stringResource(
        if (isFavorite) R.string.sheet_remove_favourite else R.string.sheet_add_favourite,
    )
    val fill by animateColorAsState(
        if (isFavorite) Busu.colors.favorite else Color.Transparent,
        DS.Motion.snappy(),
        label = "favourite fill",
    )
    val outline by animateColorAsState(
        if (isFavorite) Busu.colors.favorite else MaterialTheme.colorScheme.onSurfaceVariant,
        DS.Motion.snappy(),
        label = "favourite outline",
    )
    IconButton(
        onClick = {
            haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
            onToggle()
        },
        modifier = modifier.semantics { contentDescription = description },
    ) {
        Canvas(Modifier.size(24.dp)) {
            val star = roundedStarPath(size)
            drawPath(star, fill)
            drawPath(star, outline, style = Stroke(width = 1.75.dp.toPx(), join = StrokeJoin.Round))
        }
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
            FavoriteStarButton(isFavorite = isFavorite, onToggle = { isFavorite = !isFavorite })
            FavoriteStarButton(isFavorite = true, onToggle = {})
        }
    }
}
