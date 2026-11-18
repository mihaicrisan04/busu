package com.mihaicrisan.busucluj.design

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.isSpecified

/**
 * The one loading placeholder: a flat block, a fainter cousin of the stamp tone.
 * No border, no shadow, no shimmer. Twin of iOS `SkeletonBlock`.
 */
@Composable
fun SkeletonBlock(modifier: Modifier = Modifier, shape: Shape = CircleShape) {
    Box(modifier.background(Busu.colors.skeletonFill, shape))
}

/**
 * Stands in for one line of [style] text: reserves the real line height and
 * centres a [height]-tall bar in it, [width] wide or [widthFraction] of the space.
 */
@Composable
fun SkeletonText(
    style: TextStyle,
    height: Dp,
    modifier: Modifier = Modifier,
    widthFraction: Float = 1f,
    width: Dp = Dp.Unspecified,
    shape: Shape = CircleShape,
) {
    Box(modifier, contentAlignment = Alignment.CenterStart) {
        Text(" ", style = style, modifier = Modifier.alpha(0f))
        SkeletonBlock(
            modifier = (if (width.isSpecified) Modifier.width(width) else Modifier.fillMaxWidth(widthFraction))
                .height(height),
            shape = shape,
        )
    }
}

/**
 * The line-number slot: a chip-shaped block at the number's cap height, its
 * width varying by [index] the way short names do ("4", "25", "101").
 */
@Composable
fun SkeletonLineNumber(style: TextStyle, capHeight: Dp, index: Int, modifier: Modifier = Modifier) {
    SkeletonText(
        style = style,
        height = capHeight,
        modifier = modifier,
        width = capHeight * LineNumberWidths[index.mod(LineNumberWidths.size)],
        shape = RoundedCornerShape(capHeight / 3),
    )
}

/**
 * Wraps one skeleton row: fades it in once, [Skeleton.STAGGER_MILLIS] after
 * the row above, and hides it from accessibility. Saved, so rows scrolled back
 * into view don't fade again. [fadesIn] off where something else already
 * brings the rows in, like a sheet rising.
 */
@Composable
fun SkeletonRow(index: Int, modifier: Modifier = Modifier, fadesIn: Boolean = true, content: @Composable () -> Unit) {
    var shown by rememberSaveable { mutableStateOf(!fadesIn) }
    val alpha by animateFloatAsState(
        targetValue = if (shown) 1f else 0f,
        animationSpec = tween(Skeleton.FADE_MILLIS, delayMillis = index.coerceAtMost(12) * Skeleton.STAGGER_MILLIS),
        label = "skeleton-reveal",
    )
    LaunchedEffect(Unit) { shown = true }
    Box(modifier.graphicsLayer { this.alpha = alpha }.clearAndSetSemantics {}) { content() }
}

object Skeleton {
    const val FADE_MILLIS = 260
    const val STAGGER_MILLIS = 35

    /** Bar widths, as fractions of the text column, cycled so rows don't repeat. */
    private val widths = listOf(0.62f, 0.48f, 0.71f, 0.55f, 0.66f, 0.43f, 0.58f, 0.74f, 0.51f)

    /** Row [index]'s bar width; a different [line] in the same row lands elsewhere in the cycle. */
    fun width(index: Int, line: Int = 0): Float = widths[(index + line * 4).mod(widths.size)]
}

/** Line-number chip widths, in multiples of the cap height. */
private val LineNumberWidths = listOf(2.0f, 2.4f, 1.7f, 2.0f, 1.3f, 2.4f, 1.7f)
