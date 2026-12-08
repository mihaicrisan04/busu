package com.mihaicrisan.busucluj.design

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.mihaicrisan.busucluj.R

/** Which edge of a floating tip its tail leaves from, toward what the tip explains. */
enum class TipTail { TOP, BOTTOM, END }

/** A floating tip's widest, and the fixed width of one beside a button, clear of the row it sits in. */
val TipMaxWidth = 260.dp
val TipBesideWidth = 190.dp

/**
 * A short tip on the card surface: a title and maybe a message. No close button: a tap anywhere on it
 * sends it away. With a [tail] it floats, a small tail on that edge pointing at what it explains,
 * [tailShift] off the middle of the edge.
 */
@Composable
fun TipBubble(
    title: String,
    message: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tail: TipTail? = null,
    tailShift: Dp = 0.dp,
) {
    val shape = TipBubbleShape(tail, tailShift)
    Column(
        modifier = modifier
            .clip(shape)
            .background(Busu.colors.cardInterior)
            .border(1.dp, Busu.colors.cardBorder, shape)
            .clickable(onClickLabel = stringResource(R.string.tip_close), onClick = onClick)
            .padding(tail.contentPadding())
            // read out as it appears, without cutting off what TalkBack is saying
            .semantics { liveRegion = LiveRegionMode.Polite },
        verticalArrangement = Arrangement.spacedBy(DS.Space.xs / 2),
    ) {
        Text(
            text = title,
            modifier = Modifier.semantics { heading() },
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        message?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

/** Where a floating tip grows from and shrinks back to: the end of its tail. */
fun TipTail.origin(): TransformOrigin = when (this) {
    TipTail.TOP -> TransformOrigin(0.5f, 0f)
    TipTail.BOTTOM -> TransformOrigin(0.5f, 1f)
    TipTail.END -> TransformOrigin(1f, 0.5f)
}

private fun TipTail?.contentPadding(): PaddingValues {
    val h = DS.Space.l
    val v = DS.Space.m
    return when (this) {
        null -> PaddingValues(horizontal = h, vertical = v)
        TipTail.TOP -> PaddingValues(start = h, end = h, top = v + TailLength, bottom = v)
        TipTail.BOTTOM -> PaddingValues(start = h, end = h, top = v, bottom = v + TailLength)
        TipTail.END -> PaddingValues(start = h, end = h + TailLength, top = v, bottom = v)
    }
}

/** The rounded body and its tail as one outline, so the hairline and ripple follow both. */
private class TipBubbleShape(private val tail: TipTail?, private val tailShift: Dp) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val length = with(density) { TailLength.toPx() }
        val half = with(density) { TailWidth.toPx() } / 2
        val shift = with(density) { tailShift.toPx() }
        val radius = CornerRadius(with(density) { DS.Radii.card.toPx() })
        val endIsLeft = layoutDirection == LayoutDirection.Rtl
        val body = when (tail) {
            null -> RoundRect(0f, 0f, size.width, size.height, radius)
            TipTail.TOP -> RoundRect(0f, length, size.width, size.height, radius)
            TipTail.BOTTOM -> RoundRect(0f, 0f, size.width, size.height - length, radius)
            TipTail.END ->
                if (endIsLeft) RoundRect(length, 0f, size.width, size.height, radius)
                else RoundRect(0f, 0f, size.width - length, size.height, radius)
        }
        if (tail == null) return Outline.Rounded(body)
        val x = size.width / 2 + shift
        val y = size.height / 2 + shift
        // the two corners on the body's edge, then the point
        val (a, b, point) = when {
            tail == TipTail.TOP -> Triple(Offset(x - half, length), Offset(x + half, length), Offset(x, 0f))
            tail == TipTail.BOTTOM -> Triple(Offset(x - half, body.bottom), Offset(x + half, body.bottom), Offset(x, size.height))
            endIsLeft -> Triple(Offset(length, y - half), Offset(length, y + half), Offset(0f, y))
            else -> Triple(Offset(body.right, y - half), Offset(body.right, y + half), Offset(size.width, y))
        }
        val triangle = Path().apply {
            moveTo(a.x, a.y)
            lineTo(point.x, point.y)
            lineTo(b.x, b.y)
            close()
        }
        return Outline.Generic(Path.combine(PathOperation.Union, Path().apply { addRoundRect(body) }, triangle))
    }
}

private val TailLength = 9.dp
private val TailWidth = 18.dp

@PreviewLightDark
@Composable
private fun TipBubblePreview() {
    BusuTheme {
        Column(
            modifier = Modifier.background(Busu.colors.screen).padding(DS.Space.l),
            verticalArrangement = Arrangement.spacedBy(DS.Space.l),
        ) {
            TipBubble("Your station fits in a widget", "Add a Busu widget to your home screen.", onClick = {}, Modifier.fillMaxWidth())
            TipBubble("Stations open too", "Tap a station on the map to see which bus arrives next.", {}, Modifier.widthIn(max = TipMaxWidth), TipTail.BOTTOM)
            TipBubble("Add to favorites for quicker access.", null, {}, Modifier.widthIn(max = TipBesideWidth), TipTail.END)
        }
    }
}
