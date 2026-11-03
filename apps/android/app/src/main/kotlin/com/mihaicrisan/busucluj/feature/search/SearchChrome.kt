package com.mihaicrisan.busucluj.feature.search

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mihaicrisan.busucluj.design.DS

/**
 * Search's shared frame for both modes: results that dissolve at both edges,
 * and the query floating over the bottom one. Twin of iOS `SearchChrome`.
 */
internal object SearchChrome {
    val QueryFontSize = 24.sp

    /** The line query, free text on the page. */
    val QueryBarHeight = 48.dp

    /** The station query, a text field in a box. */
    val QueryBoxHeight = 60.dp

    /** The query floats over the list's bottom edge, this far above whatever is below it. */
    val QueryBarInset = DS.Space.s

    /** Rows fade in over this distance below the results' top edge, which is where the first one rests. */
    val ResultsTopInset = 40.dp

    /** How much of a row still shows as it slides under the mode switch. */
    const val TOP_FADE_FLOOR = 0.25f

    /** Rows run under the query and dissolve over this distance, reaching nothing at its middle. */
    val BottomFade = 72.dp

    /** Where the fade lands: the query's lower half plus its inset stay fully clear. */
    fun fadeTail(barHeight: Dp): Dp = barHeight / 2 + QueryBarInset

    /** Bottom padding for the results, so the last row can scroll clear of the query. */
    fun resultsBottomInset(barHeight: Dp): Dp = fadeTail(barHeight) + BottomFade + DS.Space.s
}

/**
 * Rows dim as they reach the opaque mode switch and slide under it, eased so the
 * fade has no visible starting line; at the bottom they fade out under the query
 * floating over [barHeight]. A real alpha mask rather than a colour wash, so it
 * reads the same in both themes.
 */
internal fun Modifier.searchResultsFade(barHeight: Dp): Modifier =
    graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            val top = SearchChrome.ResultsTopInset.toPx()
            val topStops = (0..6).map { step ->
                val t = step / 6f
                val eased = t * t * (3 - 2 * t)
                t to Color.Black.copy(alpha = SearchChrome.TOP_FADE_FLOOR + (1 - SearchChrome.TOP_FADE_FLOOR) * eased)
            }.toTypedArray()
            drawRect(
                brush = Brush.verticalGradient(*topStops, startY = 0f, endY = top),
                size = size.copy(height = top),
                blendMode = BlendMode.DstIn,
            )
            val fadeEnd = size.height - SearchChrome.fadeTail(barHeight).toPx()
            val fadeStart = fadeEnd - SearchChrome.BottomFade.toPx()
            drawRect(
                brush = Brush.verticalGradient(0f to Color.Black, 1f to Color.Transparent, startY = fadeStart, endY = fadeEnd),
                topLeft = Offset(0f, top),
                size = size.copy(height = size.height - top),
                blendMode = BlendMode.DstIn,
            )
        }
