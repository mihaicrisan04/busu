package com.mihaicrisan.busucluj.map

import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import android.content.res.Resources
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.mihaicrisan.busucluj.R
import com.mihaicrisan.busucluj.design.DS
import com.mihaicrisan.busucluj.design.RollingText
import com.mihaicrisan.busucluj.design.noRippleClickable
import com.mihaicrisan.busucluj.station.shortMinutes

private val CIRCLE_SIZE = 26.dp
private val GLYPH_SIZE = 14.dp
private val NAME_MAX_WIDTH = 220.dp

/** From the annotation's circle end to the circle's centre, which sits on the stop. */
val RouteStopLabelInset = DS.Space.xs + CIRCLE_SIZE / 2

/**
 * The open line's tapped stop: its chip grown into a capsule, a circle in the line colour with the stop glyph on the
 * stop, then the name and, while the open bus is still headed there, `· 5m`. [flipped] puts the circle on the end.
 * It grows out of the chip as [visible] turns true and shrinks back into it as it turns false. A tap opens the stop.
 * It sits in a frame as wide as it can get: Mapbox resizes an annotation frames late and clips it meanwhile, so the
 * minutes landing, or gaining a digit, widen it inside the frame instead.
 */
@Composable
fun RouteStopLabel(
    name: String,
    minutes: Int?,
    color: Color,
    flipped: Boolean,
    visible: MutableTransitionState<Boolean>,
    onOpen: () -> Unit,
) {
    val transition = rememberTransition(visible, label = "routeStopLabel")
    val progress by transition.animateFloat(
        transitionSpec = {
            if (targetState) spring(Spring.DampingRatioNoBouncy, Spring.StiffnessMediumLow) else tween(LEAVE_MILLIS)
        },
        label = "routeStopLabelProgress",
    ) { if (it) 1f else 0f }
    val openLabel = stringResource(R.string.map_open_stop)
    val style = routeStopNameStyle()
    val resources = LocalResources.current
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val frame = remember(name, style, resources, density) { routeStopLabelWidth(name, resources, measurer, style, density) }
    Box(Modifier.width(frame), contentAlignment = if (flipped) Alignment.CenterEnd else Alignment.CenterStart) {
        Row(
            modifier = Modifier
                .graphicsLayer {
                    val scale = lerp(STOP_CHIP_SIZE.toPx() / size.height, 1f, progress)
                    scaleX = scale
                    scaleY = scale
                    alpha = progress
                    val circle = RouteStopLabelInset.toPx() / size.width
                    transformOrigin = TransformOrigin(if (flipped) 1f - circle else circle, 0.5f)
                }
                .semantics(mergeDescendants = true) {}
                .noRippleClickable(onClickLabel = openLabel, onClick = onOpen)
                .dotChip(CircleShape, DotStyle.background)
                .padding(
                    start = if (flipped) DS.Space.m else DS.Space.xs,
                    end = if (flipped) DS.Space.xs else DS.Space.m,
                    top = DS.Space.xs,
                    bottom = DS.Space.xs,
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(DS.Space.s),
        ) {
            if (!flipped) StopCircle(color)
            Row(
                modifier = Modifier.weight(1f, fill = false),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                // the name gives way first: the minutes are never cut
                Text(
                    text = name,
                    style = style,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = NAME_MAX_WIDTH).weight(1f, fill = false),
                )
                if (minutes != null) {
                    Text("·", style = style, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    RollingText(
                        text = resources.shortMinutes(minutes),
                        style = style.minutes(),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
            if (flipped) StopCircle(color)
        }
    }
}

/** The label at its widest, with its widest minutes under an hour ("now" or "59m"). */
fun routeStopLabelWidth(name: String, resources: Resources, measurer: TextMeasurer, style: TextStyle, density: Density): Dp =
    with(density) {
        fun width(text: String, style: TextStyle) = measurer.measure(text, style, maxLines = 1).size.width.toDp()
        val minutes = listOf(0, 59).maxOf { width(resources.shortMinutes(it), style.minutes()) }
        val text = width(name, style).coerceAtMost(NAME_MAX_WIDTH) + width("·", style) + 5.dp * 2 + minutes
        DS.Space.xs + CIRCLE_SIZE + DS.Space.s + text + DS.Space.m
    }

/** Whether the label, grown from a stop at [x] px on a map [mapWidth] px wide, runs past the right edge and fits on the left. */
fun routeStopLabelFlips(
    name: String,
    x: Float,
    mapWidth: Int,
    resources: Resources,
    measurer: TextMeasurer,
    style: TextStyle,
    density: Density,
): Boolean =
    with(density) {
        val width = routeStopLabelWidth(name, resources, measurer, style, density).toPx()
        val inset = RouteStopLabelInset.toPx()
        val margin = DS.Space.s.toPx()
        x - inset + width > mapWidth - margin && x + inset - width >= margin
    }

@Composable
fun routeStopNameStyle(): TextStyle = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)

private fun TextStyle.minutes() = copy(fontWeight = FontWeight.ExtraBold)

@Composable
private fun StopCircle(color: Color) {
    Box(
        modifier = Modifier.requiredSize(CIRCLE_SIZE).dotChip(CircleShape, color),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_stop),
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.requiredSize(GLYPH_SIZE),
        )
    }
}

/** How long the label takes to shrink back into its stop. */
private const val LEAVE_MILLIS = 180
