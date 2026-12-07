package com.mihaicrisan.busucluj.feature.plus

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import com.mihaicrisan.busucluj.R
import com.mihaicrisan.busucluj.design.BusuTheme
import com.mihaicrisan.busucluj.design.DS
import com.mihaicrisan.busucluj.design.TabularDigits
import com.mihaicrisan.busucluj.design.rememberAnimationsEnabled
import com.mihaicrisan.busucluj.plus.TicketCount
import java.math.BigDecimal
import kotlinx.coroutines.delay

private val TicketWidth = 66.dp

/** Each ticket's tilt on the table. */
private val Tilts = listOf(-6f, 4f, -3f, 5f)

/** Each ticket starts this far along the last one, in ticket widths. */
private const val STACK_STEP = 0.68f

/** Room above and below for the tilted corners. */
private val StackInset = TicketWidth * 0.06f + 2.dp

private object Timing {
    const val LANDING = 240
    const val NEXT_TICKET = 120L
    const val FILL_DELAY = 340L
    const val FILL = 380
    const val LABEL = 220
    val ease = CubicBezierEasing(0.2f, 0.8f, 0.2f, 1f)
}

/**
 * "That's about one bus ticket a month": the whole tickets the month pays,
 * dropped on the table at a slight angle, the next one coloured only as far as
 * the money goes, then "≈ 1¼ bilete". Plays once when it first appears; with
 * animations off it is simply there.
 */
@Composable
fun PlusTicketRow(count: TicketCount, modifier: Modifier = Modifier) {
    val shares = count.shares
    val animated = rememberAnimationsEnabled()
    var landed by rememberSaveable { mutableIntStateOf(if (animated) 0 else shares.size) }
    var isFilled by rememberSaveable { mutableStateOf(!animated) }
    var showsLabel by rememberSaveable { mutableStateOf(!animated) }

    LaunchedEffect(Unit) {
        if (showsLabel) return@LaunchedEffect
        while (landed < shares.size) {
            landed++
            delay(Timing.NEXT_TICKET)
        }
        delay(Timing.FILL_DELAY - Timing.NEXT_TICKET)
        isFilled = true
        delay(Timing.FILL - Timing.NEXT_TICKET)
        showsLabel = true
    }

    val spoken = spokenLabel(count)
    Row(
        modifier = modifier.clearAndSetSemantics { contentDescription = spoken },
        horizontalArrangement = Arrangement.spacedBy(DS.Space.m),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(
                width = TicketWidth * (1 + (shares.size - 1) * STACK_STEP) + 4.dp,
                height = TicketWidth / BusTicketAspectRatio + StackInset * 2,
            ),
        ) {
            shares.forEachIndexed { index, share ->
                val isLanded = landed > index
                val landing by animateFloatAsState(if (isLanded) 1f else 0f, tween(Timing.LANDING, easing = Timing.ease), label = "landing")
                val shown by animateFloatAsState(
                    targetValue = if (share < 1 && !isFilled) 0f else share.toFloat(),
                    animationSpec = tween(Timing.FILL, easing = Timing.ease),
                    label = "share",
                )
                BusTicket(
                    share = shown,
                    modifier = Modifier
                        .offset(x = 2.dp + TicketWidth * (index * STACK_STEP), y = StackInset)
                        .width(TicketWidth)
                        .graphicsLayer {
                            alpha = landing
                            val scale = 1.08f - 0.08f * landing
                            scaleX = scale
                            scaleY = scale
                            translationY = -6.dp.toPx() * (1 - landing)
                        }
                        .rotate(Tilts[index % Tilts.size]),
                )
            }
        }
        val labelAlpha by animateFloatAsState(if (showsLabel) 1f else 0f, tween(Timing.LABEL, easing = Timing.ease), label = "label")
        Text(
            text = stringResource(if (count.isAboutOne) R.string.plus_tickets_one else R.string.plus_tickets_many, count.glyphs),
            style = plusType(14).copy(fontFeatureSettings = TabularDigits),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            modifier = Modifier.graphicsLayer { alpha = labelAlpha },
        )
    }
}

/** "About one and a quarter bus tickets a month" */
@Composable
private fun spokenLabel(count: TicketCount): String {
    if (count.aboutWhole == 0) return stringResource(R.string.plus_tickets_spoken_less)
    val plural = when (count.aboutFraction) {
        TicketCount.Fraction.ZERO -> R.plurals.plus_tickets_spoken
        TicketCount.Fraction.QUARTER -> R.plurals.plus_tickets_spoken_quarter
        TicketCount.Fraction.THIRD -> R.plurals.plus_tickets_spoken_third
        TicketCount.Fraction.HALF -> R.plurals.plus_tickets_spoken_half
        TicketCount.Fraction.TWO_THIRDS -> R.plurals.plus_tickets_spoken_two_thirds
        TicketCount.Fraction.THREE_QUARTERS -> R.plurals.plus_tickets_spoken_three_quarters
    }
    return pluralStringResource(plural, count.aboutWhole, count.aboutWhole)
}

/** `ticket.svg`'s layout, in its 72 × 24 units. */
private object TicketGeometry {
    val size = Size(72f, 24f)
    val stripe = Rect(7f, 0f, 12f, 24f)
    val dots = listOf(4f, 9.33f, 14.67f, 20f).map { Offset(stripe.center.x, it) }
    const val DOT_RADIUS = 0.85f
    val printLines = listOf(Rect(17f, 5.6f, 47f, 7.4f), Rect(17f, 11.1f, 39f, 12.9f), Rect(17f, 16.6f, 44f, 18.4f))
    val blocks = listOf(Rect(55f, 4f, 67f, 10f), Rect(55f, 14f, 67f, 20f))
    const val BLOCK_RADIUS = 1.5f
    const val CORNER_RADIUS = 2.5f

    /** The torn edge zigzags between these two x positions every [TEAR_STEP] units. */
    const val TEAR_INNER = 1.9f
    const val TEAR_OUTER = 0.4f
    const val TEAR_STEP = 1.5f

    /** The ticket's paper: rounded on the right, torn on the left. */
    val paper = Path().apply {
        moveTo(TEAR_INNER, 0f)
        lineTo(size.width - CORNER_RADIUS, 0f)
        quadraticTo(size.width, 0f, size.width, CORNER_RADIUS)
        lineTo(size.width, size.height - CORNER_RADIUS)
        quadraticTo(size.width, size.height, size.width - CORNER_RADIUS, size.height)
        lineTo(TEAR_INNER, size.height)
        var tooth = size.height - TEAR_STEP
        var index = 0
        while (tooth > 0) {
            lineTo(if (index % 2 == 0) TEAR_OUTER else TEAR_INNER, tooth)
            tooth -= TEAR_STEP
            index++
        }
        close()
    }
}

internal const val BusTicketAspectRatio = 72f / 24f

/**
 * A Cluj bus ticket, flat: paper with a torn left edge, the orange-red stripe
 * with its punch dots, print lines and the faint blocks on the right. The part
 * past [share] is greyed out, past a dashed perforation.
 */
@Composable
fun BusTicket(modifier: Modifier = Modifier, share: Float = 1f) {
    val colors = PlusPalette.colors
    Canvas(modifier.aspectRatio(BusTicketAspectRatio)) {
        val geometry = TicketGeometry
        scale(size.width / geometry.size.width, size.height / geometry.size.height, pivot = Offset.Zero) {
            val paidWidth = geometry.size.width * share
            if (share < 1f) ticketLayers(colors.ticketUnpaid)
            clipRect(right = paidWidth) { ticketLayers(colors.ticketPaid) }
            if (share > 0f && share < 1f) {
                drawLine(
                    color = colors.ticketUnpaid.dots,
                    start = Offset(paidWidth, 1f),
                    end = Offset(paidWidth, geometry.size.height - 1f),
                    strokeWidth = 0.45f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(0.75f, 0.55f)),
                )
            }
            drawPath(geometry.paper, colors.ticketEdge, style = Stroke(width = 0.27f))
        }
    }
}

private fun DrawScope.ticketLayers(colors: TicketColors) {
    val geometry = TicketGeometry
    drawPath(geometry.paper, colors.paper)
    drawRect(colors.stripe, geometry.stripe.topLeft, geometry.stripe.size)
    geometry.dots.forEach { drawCircle(colors.dots, geometry.DOT_RADIUS, it) }
    geometry.printLines.forEach { drawRoundRect(colors.print, it.topLeft, it.size, CornerRadius(it.height / 2)) }
    geometry.blocks.forEach { drawRoundRect(colors.pattern, it.topLeft, it.size, CornerRadius(geometry.BLOCK_RADIUS)) }
}

@PreviewLightDark
@Composable
private fun PlusTicketRowPreview() {
    BusuTheme { PlusTicketRow(TicketCount.of(BigDecimal("4.17"))!!) }
}
