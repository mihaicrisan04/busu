package com.mihaicrisan.busucluj.feature.onboarding

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mihaicrisan.busucluj.R
import com.mihaicrisan.busucluj.data.model.StationLine
import com.mihaicrisan.busucluj.design.Busu
import com.mihaicrisan.busucluj.design.DS
import com.mihaicrisan.busucluj.design.FavoriteStarGlyph
import com.mihaicrisan.busucluj.design.LineNumber
import com.mihaicrisan.busucluj.design.SheetHandle
import com.mihaicrisan.busucluj.design.TabularDigits
import com.mihaicrisan.busucluj.design.TransitMode
import com.mihaicrisan.busucluj.design.litCard
import com.mihaicrisan.busucluj.design.rememberAnimationsEnabled
import com.mihaicrisan.busucluj.design.reveal
import com.mihaicrisan.busucluj.feature.map.sheet.StationLineRowSample
import com.mihaicrisan.busucluj.widget.SampleLine
import com.mihaicrisan.busucluj.widget.WidgetSamples
import com.mihaicrisan.busucluj.widget.shadowBleed
import com.mihaicrisan.busucluj.widget.widgetShadow
import kotlin.math.abs
import kotlinx.coroutines.delay

/**
 * Page 2's card: a station sheet at its first height, drawn by the real station
 * rows with sample buses at 9:41, no network. Line 30 rolls from 3 to 2 minutes
 * once the rows are in; with animations removed it's already at 2.
 */
@Composable
internal fun OnboardingStationCard(shown: Boolean, modifier: Modifier = Modifier) {
    val animations = rememberAnimationsEnabled()
    var arrived by remember { mutableStateOf(!animations) }
    LaunchedEffect(shown) {
        if (!shown || arrived) return@LaunchedEffect
        delay(ArrivalDelayMillis)
        arrived = true
    }
    val lines = remember(arrived) { sampleLines(firstBusExtraMinute = !arrived) }
    OnboardingCard(
        shown = shown,
        modifier = modifier,
        contentPadding = PaddingValues(top = 10.dp, start = 20.dp, end = 20.dp, bottom = DS.Space.s),
    ) {
        SheetHandle(Modifier.align(Alignment.CenterHorizontally))
        Row(
            modifier = Modifier.padding(top = DS.Space.card, bottom = DS.Space.s),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Sora",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                modifier = Modifier.weight(1f),
            )
            StarDisc(Busu.colors.screen) {
                FavoriteStarGlyph(isFavorite = false, outline = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Hairline()
        lines.forEachIndexed { index, line ->
            key(line.tripId) {
                Column(Modifier.reveal(shown, delayMillis = 150 + index * 35)) {
                    StationLineRowSample(line)
                    if (index < lines.lastIndex) Hairline()
                }
            }
        }
    }
}

/**
 * Page 3's card: line 25's two departure wheels at a fixed 9:41, drawn with the
 * timetable drums' falloff (the real drums read the live clock). The wheels
 * settle on the next departure, then the star fills yellow with one haptic.
 */
@Composable
internal fun OnboardingTimetableCard(shown: Boolean, modifier: Modifier = Modifier) {
    val animations = rememberAnimationsEnabled()
    val haptics = LocalHapticFeedback.current
    // 0 rests a departure early, 1 on the next one
    val settle = remember { Animatable(if (animations) 0f else 1f) }
    var starred by remember { mutableStateOf(!animations) }
    LaunchedEffect(shown) {
        if (!shown || starred) return@LaunchedEffect
        delay(SettleDelayMillis)
        settle.animateTo(1f, DS.Motion.snappy())
        starred = true
        haptics.performHapticFeedback(HapticFeedbackType.Confirm)
    }
    val color = Busu.colors.forLine(TransitMode.TROLLEYBUS, "25")
    OnboardingCard(
        shown = shown,
        modifier = modifier,
        contentPadding = PaddingValues(top = 22.dp, start = 20.dp, end = 20.dp, bottom = 20.dp),
        spacing = 18.dp,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(DS.Space.m), verticalAlignment = Alignment.CenterVertically) {
            LineNumber(shortName = "25", color = color, size = 34.sp)
            Text(
                text = stringResource(R.string.onboarding_direction, "Disp. Clăbucet", "Snagov Nord"),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f),
            )
            StarDisc(color.copy(alpha = 0.14f)) {
                FavoriteStarGlyph(isFavorite = starred, outline = color)
            }
        }
        Hairline()
        Row(horizontalArrangement = Arrangement.spacedBy(DS.Space.l)) {
            SampleWheel("Disp. Clăbucet", SelectedTimes, isSelected = true, settle = { settle.value }, Modifier.weight(1f))
            SampleWheel("Snagov Nord", OtherTimes, isSelected = false, settle = { settle.value }, Modifier.weight(1f))
        }
    }
}

/**
 * One wheel: the origin over four of five departures, resting on the second
 * row like the real drum. [settle] 0 rests on the second departure, 1 on the
 * third: the wheel rolls up one row as it settles.
 */
@Composable
private fun SampleWheel(origin: String, times: List<String>, isSelected: Boolean, settle: () -> Float, modifier: Modifier = Modifier) {
    val rowHeight = with(LocalDensity.current) { WheelRowHeight.toDp() }
    val ink = MaterialTheme.colorScheme.onSurface
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = "$origin →",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = if (isSelected) MaterialTheme.colorScheme.primary else ink.copy(alpha = 0.3f),
            maxLines = 1,
        )
        Box(Modifier.fillMaxWidth().height(rowHeight * WheelRows).clipToBounds()) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .wrapContentHeight(Alignment.Top, unbounded = true)
                    .graphicsLayer { translationY = -settle() * WheelRowHeight.toPx() },
            ) {
                times.forEachIndexed { index, time ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(rowHeight)
                            .graphicsLayer {
                                val falloff = Falloff.at(abs(index - settle() - RestingRow))
                                scaleX = falloff.scale
                                scaleY = falloff.scale
                                alpha = falloff.alpha
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = time,
                            style = MaterialTheme.typography.headlineMedium.copy(fontFeatureSettings = TabularDigits),
                            fontWeight = FontWeight.ExtraBold,
                            color = ink.copy(alpha = if (time < SampleClock) PastAlpha else 1f),
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

/** The drums' falloff: a row one away from the resting one shrinks to 0.92 and fades to 0.70, two away 0.84 and 0.45. */
private data class Falloff(val scale: Float, val alpha: Float) {
    companion object {
        fun at(distance: Float): Falloff {
            val d = distance.coerceIn(0f, 2f)
            val alpha = if (d <= 1f) 1f - 0.30f * d else 0.70f - 0.25f * (d - 1f)
            return Falloff(scale = 1f - 0.08f * d, alpha = alpha)
        }
    }
}

/** The sample cards' surface: the sheet's 28 dp corners, the card fill and rim, a soft neutral shadow. Decorative. */
@Composable
private fun OnboardingCard(
    shown: Boolean,
    modifier: Modifier,
    contentPadding: PaddingValues,
    spacing: Dp = 0.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(CardRadius)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clearAndSetSemantics {}
            .reveal(shown, delayMillis = 50, bleed = CardShadowBleed)
            .widgetShadow(shape, CardShadowRadius, CardShadowOffset)
            .background(Busu.colors.cardInterior, shape)
            .litCard(CardRadius)
            .padding(contentPadding),
        verticalArrangement = Arrangement.spacedBy(spacing),
        content = content,
    )
}

/** A 40 dp disc behind a star, as the sheets draw their favourite button. */
@Composable
private fun StarDisc(fill: Color, star: @Composable () -> Unit) {
    Box(Modifier.size(40.dp).background(fill, CircleShape), contentAlignment = Alignment.Center) { star() }
}

@Composable
private fun Hairline() {
    HorizontalDivider(thickness = 1.dp, color = Busu.colors.cardBorder)
}

/** Page 2's station at 9:41: each line due live, then two more timetable passes; [firstBusExtraMinute] holds line 30 a minute further out. */
private fun sampleLines(firstBusExtraMinute: Boolean): List<StationLine> = WidgetSamples.stationLines(
    listOf(
        SampleLine("30", "Cart. Grigorescu", listOf(if (firstBusExtraMinute) 3 else 2), routeId = 30, scheduled = listOf(10, 18)),
        SampleLine("35", "P-ța Gării", listOf(6), routeId = 35, scheduled = listOf(17, 28)),
        SampleLine("24", "Bucium", listOf(11), routeId = 24, scheduled = listOf(26, 41)),
        SampleLine("A1", "Aeroport", listOf(14), routeId = 1001, scheduled = listOf(34, 54)),
    ),
)

private const val ArrivalDelayMillis = 900L
private const val SettleDelayMillis = 800L

private val SelectedTimes = listOf("09:34", "09:39", "09:44", "09:49", "09:54")
private val OtherTimes = listOf("09:29", "09:36", "09:43", "09:50", "09:58")

/** The sample clock: earlier departures are past. */
private const val SampleClock = "09:41"
private const val PastAlpha = 0.38f
private const val WheelRows = 4

/** Where the resting departure sits in the wheel's window: second from the top. */
private const val RestingRow = 1

/** In sp so the rows grow with the font scale like the drums'. */
private val WheelRowHeight = 44.sp

private val CardRadius = 28.dp
private val CardShadowRadius = 5.dp
private val CardShadowOffset = DpOffset(0.dp, 2.dp)

/** How far the card's shadow reaches past it, so its entrance leaves it room. */
private val CardShadowBleed = shadowBleed(CardShadowRadius, CardShadowOffset)
