package com.mihaicrisan.busucluj.feature.whatsnew

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mihaicrisan.busucluj.R
import com.mihaicrisan.busucluj.design.DS
import com.mihaicrisan.busucluj.feature.plus.PlusBadge
import com.mihaicrisan.busucluj.feature.plus.PlusIcons
import com.mihaicrisan.busucluj.feature.plus.dayText
import com.mihaicrisan.busucluj.plus.Plus
import kotlin.math.abs
import kotlin.math.sign
import kotlinx.coroutines.launch

/**
 * The part of the sheet that changes per item: the graphic, then the chip and
 * the description in a block as tall as the tallest item's. A sideways swipe
 * follows the finger and commits past a third of the width or on a fling; the
 * outgoing page slides 40 dp and fades while the incoming one comes in from
 * the other side. Vertical drags are left to the sheet. Without animations
 * the pages crossfade in place.
 */
@Composable
internal fun WhatsNewPager(
    pages: List<WhatsNewPage>,
    language: String,
    selection: Int,
    beat: (Int) -> Boolean,
    graphicHeight: Dp,
    animate: Boolean,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val slide = with(LocalDensity.current) { PageSlide.toPx() }
    val offsets = remember(pages.size) { List(pages.size) { Animatable(0f) } }
    // the finger's pull on each page, set straight from the gesture; a page let go of keeps its pull as it leaves
    val pulls = remember(pages.size) { List(pages.size) { 0f }.toMutableStateList() }
    var holding by remember { mutableStateOf(false) }
    fun rest(index: Int) = when {
        !animate || index == selection -> 0f
        index < selection -> -slide
        else -> slide
    }
    LaunchedEffect(selection, holding, animate, pages.size) {
        if (!holding && selection in pages.indices) {
            offsets[selection].snapTo(offsets[selection].value + pulls[selection])
            pulls[selection] = 0f
        }
        offsets.forEachIndexed { index, offset ->
            launch {
                offset.animateTo(rest(index), DS.Motion.snappy())
                // out of sight now, so it comes back from its own side
                if (index != selection) pulls[index] = 0f
            }
        }
    }
    val current by rememberUpdatedState(selection)
    val select by rememberUpdatedState(onSelect)

    fun released(page: Int, translation: Float, velocity: Float, width: Float) {
        val target = if (translation < 0) page + 1 else page - 1
        val fling = abs(velocity) > FlingVelocity && sign(velocity) == sign(translation)
        val committed = translation != 0f && (abs(translation) > width / 3 || fling)
        // a tab or Next tapped mid-swipe already moved on
        if (committed && page == current && target in pages.indices) select(target)
        holding = false
    }

    Column(
        modifier.pointerInput(pages.size) {
            val tracker = VelocityTracker()
            var page = 0
            var total = 0f
            detectHorizontalDragGestures(
                onDragStart = {
                    tracker.resetTracking()
                    page = current
                    total = 0f
                    holding = true
                },
                onDragEnd = { released(page, total, tracker.calculateVelocity().x, size.width.toFloat()) },
                onDragCancel = { released(page, 0f, 0f, size.width.toFloat()) },
            ) { change, amount ->
                change.consume()
                tracker.addPosition(change.uptimeMillis, change.position)
                total += amount
                val pastEnd = (page == 0 && total > 0) || (page == pages.lastIndex && total < 0)
                pulls[page] = if (pastEnd) total * RubberBand else total
            }
        },
        verticalArrangement = Arrangement.spacedBy(SectionGap),
    ) {
        // a graphic given less than its natural height shrinks whole, keeping its shape, rather than losing its bottom
        val graphicWidth = graphicHeight * (GraphicCanvas.width / GraphicCanvas.height)
        Box(Modifier.fillMaxWidth().height(graphicHeight), contentAlignment = Alignment.TopCenter) {
            pages.forEachIndexed { index, page ->
                WhatsNewGraphic(
                    id = page.graphic,
                    icon = page.icon,
                    beat = beat(index),
                    modifier = Modifier.size(graphicWidth, graphicHeight).pageMotion(index, selection, offsets, pulls, animate),
                )
            }
        }
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            // every item laid out unseen, so the block is as tall as the tallest and nothing moves between items
            pages.forEach { ItemText(it, language, Modifier.graphicsLayer { alpha = 0f }.clearAndSetSemantics {}) }
            pages.forEachIndexed { index, page ->
                val hidden = if (index == selection) Modifier else Modifier.clearAndSetSemantics {}
                ItemText(page, language, hidden.pageMotion(index, selection, offsets, pulls, animate))
            }
        }
    }
}

private val PageSlide = 40.dp
private val SectionGap = 20.dp

/** Pixels per second past which a short swipe still turns the page. */
private const val FlingVelocity = 1200f

/** How much of the finger's travel a page follows past either end. */
private const val RubberBand = 0.3f

/** Only the current page shows; it follows the finger while the others wait to its sides. */
@Composable
private fun Modifier.pageMotion(index: Int, selection: Int, offsets: List<Animatable<Float, *>>, pulls: List<Float>, animate: Boolean): Modifier {
    val alpha by animateFloatAsState(if (index == selection) 1f else 0f, if (animate) DS.Motion.snappy() else DS.Motion.fade(), label = "page")
    return graphicsLayer {
        translationX = (offsets.getOrNull(index)?.value ?: 0f) + (pulls.getOrNull(index) ?: 0f)
        this.alpha = alpha
    }
}

/** An item's chip, while the gift runs, over its description: the title as a bold lead, then the body. */
@Composable
private fun ItemText(page: WhatsNewPage, language: String, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val title = page.title.text(language)
    val description = remember(page, language, colors) {
        buildAnnotatedString {
            withStyle(SpanStyle(color = colors.onSurface, fontWeight = FontWeight.Bold)) { append(leadOf(title)) }
            append(" ")
            append(page.body.text(language))
        }
    }
    Column(
        modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(DS.Space.m),
    ) {
        page.chip?.let { WhatsNewChipBadge(it) }
        Text(
            description,
            style = MaterialTheme.typography.bodyLarge,
            color = colors.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 10.dp),
        )
    }
}

/** "Free until 8 March", with the gift's real last day in the reader's language: the gift chip every surface draws. */
@Composable
private fun WhatsNewChipBadge(chip: WhatsNewChip) {
    val day = dayText(Plus.giftLastDay(Plus.giftEndsAt))
    val text = when (chip) {
        WhatsNewChip.GIFT -> stringResource(R.string.plus_status_gift, day)
        WhatsNewChip.IN_PLUS -> stringResource(R.string.whats_new_chip_in_plus, day)
    }
    PlusBadge(text, icon = PlusIcons.Gift, large = true)
}
