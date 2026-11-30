package com.mihaicrisan.busucluj.feature.plus

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mihaicrisan.busucluj.R
import com.mihaicrisan.busucluj.design.DS
import com.mihaicrisan.busucluj.design.rememberAnimationsEnabled
import com.mihaicrisan.busucluj.plus.PlusSlide
import kotlinx.coroutines.delay

private val PlusSlide.title: Int
    get() = when (this) {
        PlusSlide.STATION -> R.string.plus_slide_station_title
        PlusSlide.WIDGETS -> R.string.plus_slide_widgets_title
        PlusSlide.LOCK_SCREEN -> R.string.plus_slide_lock_screen_title
        PlusSlide.LIVE -> R.string.plus_slide_live_title
        PlusSlide.ICONS -> R.string.plus_slide_icons_title
    }

private val PlusSlide.line: Int
    get() = when (this) {
        PlusSlide.STATION -> R.string.plus_slide_station_line
        PlusSlide.WIDGETS -> R.string.plus_slide_widgets_line
        PlusSlide.LOCK_SCREEN -> R.string.plus_slide_lock_screen_line
        PlusSlide.LIVE -> R.string.plus_slide_live_line
        PlusSlide.ICONS -> R.string.plus_slide_icons_line
    }

private const val DWELL_MILLIS = 7_000L
private const val GLIDE_MILLIS = 700

/** Enough turns of the slides in each direction that the strip never ends under a finger. */
private const val TURNS = 1_000

/**
 * The paywall's hero: the slides glide forward every few seconds, follow a
 * finger, wait while it's on them, and stay put when animations are off.
 * [artScale] fits the 440 dp art to the screen, [barHeight] is the top bar over it; it opens on [opening].
 */
@Composable
fun PlusHeroCarousel(artScale: Float, barHeight: Dp, fold: PlusFold, opening: PlusSlide, modifier: Modifier = Modifier) {
    val slides = PlusSlide.entries
    val pager = rememberPagerState(initialPage = slides.size * TURNS + opening.ordinal) { slides.size * TURNS * 2 }
    val glides = rememberAnimationsEnabled()

    LaunchedEffect(pager.settledPage, glides) {
        if (!glides) return@LaunchedEffect
        delay(DWELL_MILLIS)
        if (!pager.isScrollInProgress) pager.animateScrollToPage(pager.settledPage + 1, animationSpec = tween(GLIDE_MILLIS))
    }

    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(fold.dotsGap.dp)) {
        HorizontalPager(state = pager, verticalAlignment = Alignment.Top) { page ->
            HeroPage(slides[page % slides.size], artScale, barHeight, fold)
        }
        Row(Modifier.clearAndSetSemantics {}, horizontalArrangement = Arrangement.spacedBy(DS.Space.s)) {
            slides.forEach { slide ->
                val color by animateColorAsState(
                    targetValue = Color.White.copy(alpha = if (slide == slides[pager.currentPage % slides.size]) 1f else 0.35f),
                    animationSpec = DS.Motion.snappy(),
                    label = "dot",
                )
                Box(Modifier.size(7.dp).background(color, CircleShape))
            }
        }
    }
}

/** One slide: the art, its title and its line. */
@Composable
private fun HeroPage(slide: PlusSlide, artScale: Float, barHeight: Dp, fold: PlusFold) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        // a negative gap tucks the title into the empty bottom of the art
        verticalArrangement = Arrangement.spacedBy(fold.titleGap.dp),
    ) {
        PlusHeroArt(slide, artScale, barHeight, Modifier.clearAndSetSemantics {})
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(fold.lineGap.dp)) {
            Text(
                text = stringResource(slide.title),
                style = plusType(31),
                color = Color.White,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = DS.Space.xl).semantics { heading() },
            )
            Box(Modifier.heightIn(min = 44.dp).padding(horizontal = 40.dp), contentAlignment = Alignment.TopCenter) {
                Text(
                    text = stringResource(slide.line),
                    style = plusType(17, FontWeight.SemiBold),
                    color = Color.White.copy(alpha = 0.84f),
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}
