package com.mihaicrisan.busucluj.feature.whatsnew

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import com.mihaicrisan.busucluj.R
import com.mihaicrisan.busucluj.design.Busu
import com.mihaicrisan.busucluj.design.DS
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * One pill per item: numbers in circles, the current one stretched over the
 * rest of the row with its number and label centred, filling from the start
 * edge by [progress] (0 to 1). Switching reads as one pill sliding shut while
 * the next slides open, its label clipped inside, no fade or scale. Each pill
 * jumps to its item. Text stops growing at [MaxFontScale] so the label keeps
 * its room next to the circles; a label that still doesn't fit shrinks a
 * little, and one too long even then takes the number's place as the pill
 * opens, before it would end in an ellipsis, like iOS.
 */
@Composable
internal fun WhatsNewTabs(
    labels: List<String>,
    selection: Int,
    progress: () -> Float,
    animate: Boolean,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(density.density, min(density.fontScale, MaxFontScale))) {
        BoxWithConstraints(modifier.fillMaxWidth()) {
            val rowWidth = maxWidth
            Row(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(PillLayout.Gap)) {
                labels.forEachIndexed { index, label ->
                    Pill(
                        number = index + 1,
                        label = label,
                        count = labels.size,
                        rowWidth = rowWidth,
                        isActive = index == selection,
                        progress = progress,
                        animate = animate,
                        onClick = { onSelect(index) },
                    )
                }
            }
        }
    }
}

private const val MaxFontScale = 1.3f

@Composable
private fun Pill(
    number: Int,
    label: String,
    count: Int,
    rowWidth: Dp,
    isActive: Boolean,
    progress: () -> Float,
    animate: Boolean,
    onClick: () -> Unit,
) {
    val style = MaterialTheme.typography.titleMedium
    val labelStyle = style.copy(fontWeight = FontWeight.Bold)
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    fun widthOf(text: String, style: TextStyle) =
        with(density) { measurer.measure(text, style, maxLines = 1, softWrap = false).size.width.toDp() }
    val stretched = PillLayout.stretched(rowWidth, count)
    val (shown, layout) = remember(label, labelStyle, density, stretched) {
        fun at(scale: Float) = labelStyle.copy(fontSize = labelStyle.fontSize * scale)
        val fit = PillLayout.fit(stretched) { widthOf(label, at(it)) }
        val shown = at(fit.scale)
        shown to PillLayout(stretched, widthOf(label, shown), fit.numbered)
    }
    // read in layout and draw only, so the slide doesn't recompose the pill every frame
    val width = animateDpAsState(if (isActive) stretched else PillLayout.Height, if (animate) DS.Motion.snappy() else snap(), label = "pill")
    val openness = { if (stretched > PillLayout.Height) ((width.value - PillLayout.Height) / (stretched - PillLayout.Height)).coerceIn(0f, 1f) else 1f }
    val ink = if (isActive) Busu.colors.deep else MaterialTheme.colorScheme.onSurfaceVariant
    val description = stringResource(R.string.whats_new_tab_description, label, number, count)

    Box(
        Modifier
            .layout { measurable, constraints ->
                val size = width.value.roundToPx()
                val placeable = measurable.measure(constraints.copy(minWidth = size, maxWidth = size))
                layout(placeable.width, placeable.height) { placeable.place(0, 0) }
            }
            .height(PillLayout.Height)
            .clip(CircleShape)
            .background(Busu.colors.cardInterior)
            .semantics { contentDescription = description }
            .selectable(selected = isActive, role = Role.Tab, onClick = onClick),
    ) {
        if (isActive) {
            val fill = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = progress()
                        transformOrigin = TransformOrigin(0f, 0.5f)
                    }
                    .background(fill),
            )
        }
        // the number and label always at full width; the pill's own width decides how much shows
        Box(
            Modifier
                .fillMaxSize()
                .padding(horizontal = PillLayout.Inset)
                .clipToBounds()
                .clearAndSetSemantics {},
            contentAlignment = Alignment.CenterStart,
        ) {
            Row(
                Modifier
                    .wrapContentWidth(Alignment.Start, unbounded = true)
                    .offset { IntOffset((layout.openOffset * openness()).roundToPx(), 0) },
                horizontalArrangement = Arrangement.spacedBy(PillLayout.LabelGap),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "$number",
                    style = style.copy(fontWeight = if (isActive) FontWeight.ExtraBold else FontWeight.Bold),
                    color = ink,
                    maxLines = 1,
                    softWrap = false,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .width(PillLayout.NumberSlot)
                        .graphicsLayer { alpha = if (layout.numbered) 1f else 1f - openness() },
                )
                Text(
                    label,
                    style = shown,
                    color = ink,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.width(layout.labelSlot),
                )
            }
        }
    }
}

/**
 * The stretched pill's insides: the number's slot centred in the closed
 * circle, then the label, moved by [openOffset] once open so the label sits
 * centred, in the number's place when it isn't [numbered]. [labelWidth] is
 * the label at the size it's drawn.
 */
internal class PillLayout(stretched: Dp, labelWidth: Dp, val numbered: Boolean = true) {
    /** The label's room, past the number when it stays. */
    val labelRoom: Dp = roomFor(stretched, numbered)

    /** The label's own width, cut short only when the room is. */
    val labelSlot: Dp = minOf(labelWidth, labelRoom)

    val centring: Dp = (labelRoom - labelSlot) / 2

    val openOffset: Dp = centring - if (numbered) 0.dp else NumberSlot + LabelGap

    companion object {
        val Height = 48.dp
        val Gap = DS.Space.s
        val NumberSlot = 24.dp
        val LabelGap = DS.Space.s
        val Inset = (Height - NumberSlot) / 2

        /** A label this much smaller still reads; past it, it takes the number's room, then ends in an ellipsis. */
        const val MinLabelScale = 0.75f

        /** The current pill's width: the row less the circles and their gaps. */
        fun stretched(rowWidth: Dp, count: Int): Dp =
            (rowWidth - (Height + Gap) * (count - 1)).coerceAtLeast(Height)

        fun roomFor(stretched: Dp, numbered: Boolean = true): Dp =
            (stretched - Inset * 2 - if (numbered) NumberSlot + LabelGap else 0.dp).coerceAtLeast(0.dp)

        /**
         * The label's size in the [stretched] pill, [widthAt] giving its width at a scale: the largest down to
         * [MinLabelScale] that fits beside the number, else in the number's place, else the smallest there, ending
         * in an ellipsis. Text isn't exactly proportional to its size, so each guess is measured, a hundredth at a time.
         */
        fun fit(stretched: Dp, widthAt: (Float) -> Dp): LabelFit {
            val natural = widthAt(1f)
            for (numbered in listOf(true, false)) {
                val room = roomFor(stretched, numbered)
                if (natural <= room) return LabelFit(1f, numbered)
                val smallest = (MinLabelScale * 100).roundToInt()
                var hundredths = floor(room / natural * 100).toInt().coerceIn(smallest, 100)
                while (hundredths > smallest && widthAt(hundredths / 100f) > room) hundredths--
                if (widthAt(hundredths / 100f) <= room) return LabelFit(hundredths / 100f, numbered)
            }
            return LabelFit(MinLabelScale, numbered = false)
        }
    }

    data class LabelFit(val scale: Float, val numbered: Boolean)
}
