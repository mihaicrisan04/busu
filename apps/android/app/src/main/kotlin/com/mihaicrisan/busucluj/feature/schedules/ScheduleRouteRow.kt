package com.mihaicrisan.busucluj.feature.schedules

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mihaicrisan.busucluj.R
import com.mihaicrisan.busucluj.data.local.LocalRoute
import com.mihaicrisan.busucluj.data.model.Departure
import com.mihaicrisan.busucluj.design.Busu
import com.mihaicrisan.busucluj.design.BusuTheme
import com.mihaicrisan.busucluj.design.DS
import com.mihaicrisan.busucluj.design.rememberAnimationsEnabled
import com.mihaicrisan.busucluj.design.LineNumber
import com.mihaicrisan.busucluj.design.Nunito
import com.mihaicrisan.busucluj.design.PageDots
import com.mihaicrisan.busucluj.design.Skeleton
import com.mihaicrisan.busucluj.design.SkeletonLineNumber
import com.mihaicrisan.busucluj.design.SkeletonText
import com.mihaicrisan.busucluj.design.lineNumberStyle
import kotlin.math.absoluteValue
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first

/**
 * Transit-style line row: the line number is **pinned** (same on both directions)
 * while the direction-specific content — boarding stop and minutes-until-next —
 * pages horizontally beneath it. The minutes fade continuously with the scroll so
 * they're gone before sliding under the pinned number. Tapping anywhere in the
 * row opens the line.
 */
@Composable
fun ScheduleRouteRow(
    route: LocalRoute,
    summary: RouteScheduleSummary?,
    isLoaded: Boolean,
    nowMinutes: Int,
    onSelect: (directionId: Int) -> Unit,
    modifier: Modifier = Modifier,
    peekRequest: Int? = null,
    onPeekPlayed: () -> Unit = {},
    onSwiped: () -> Unit = {},
) {
    val directions = summary?.directions.orEmpty()
    val color = route.color()
    val pagerState = rememberPagerState(pageCount = { directions.size.coerceAtLeast(1) })
    val haptics = LocalHapticFeedback.current
    val label = stringResource(R.string.line_content_description, route.shortName)

    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }
            .drop(1)
            .collect { haptics.performHapticFeedback(HapticFeedbackType.SegmentTick) }
    }
    LaunchedEffect(pagerState) {
        pagerState.interactionSource.interactions.filterIsInstance<DragInteraction.Start>().first()
        onSwiped()
    }
    // waits for the summary too: the pager only exists once both directions load
    val animationsOn = rememberAnimationsEnabled()
    LaunchedEffect(peekRequest, directions.size) {
        if (peekRequest == null || directions.size < 2 || pagerState.currentPage != 0 || !animationsOn) {
            return@LaunchedEffect
        }
        delay(PEEK_DELAY_MS)
        pagerState.peek()
        onPeekPlayed()
    }

    val currentDirectionId = directions.getOrNull(pagerState.currentPage)?.directionId ?: 0
    val pageInset = Modifier.padding(horizontal = DS.Space.l)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(color.copy(alpha = 0.08f))
            .clickable { onSelect(currentDirectionId) }
            .clearAndSetSemantics { contentDescription = label },
    ) {
        Crossfade(isLoaded, Modifier.padding(vertical = DS.Space.l), DS.Motion.fade(), label = "row-loaded") { loaded ->
            when {
                !loaded -> SkeletonPage(route.routeId, pageInset) { LineNumber(route.shortName, color) }
                directions.isEmpty() -> NoScheduleRow(route, color, pageInset)
                directions.size == 1 ->
                    DirectionPage(directions[0], route, color, nowMinutes, modifier = pageInset)

                else -> Box {
                    HorizontalPager(state = pagerState) { page ->
                        DirectionPage(
                            direction = directions[page],
                            route = route,
                            color = color,
                            nowMinutes = nowMinutes,
                            numberHidden = true,
                            minutesAlpha = minutesAlpha(
                                pagerState.currentPage + pagerState.currentPageOffsetFraction,
                                page,
                            ),
                            modifier = pageInset,
                        )
                    }
                    // the pinned number sits above the paging content, which slides beneath it
                    LineNumber(route.shortName, color, pageInset.align(Alignment.TopStart))
                }
            }
        }
        if (directions.size > 1) {
            PageDots(
                count = directions.size,
                current = pagerState.currentPage,
                color = color,
                size = 5.dp,
                restAlpha = 0.3f,
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 6.dp),
            )
        }
    }
}

/**
 * A one-off nudge hinting that the row swipes: the next direction slides in
 * about an eighth of a page, then springs back — a real pager scroll, so it
 * moves exactly like a swipe would.
 */
private suspend fun PagerState.peek() {
    val distance = layoutInfo.pageSize * PEEK_FRACTION
    animateScrollBy(distance, tween(250))
    animateScrollBy(-distance, spring(dampingRatio = 0.55f, stiffness = 130f))
}

private const val PEEK_DELAY_MS = 600L
private const val PEEK_FRACTION = 0.12f

/**
 * Linear fade with scroll distance: full when this page is centered, gone by the
 * time it's one page away — so fading is underway from the first drag.
 */
private fun minutesAlpha(progress: Float, page: Int): Float =
    1f - minOf((progress - page).absoluteValue, 1f)

@Composable
private fun DirectionPage(
    direction: DirectionSchedule,
    route: LocalRoute,
    color: Color,
    nowMinutes: Int,
    modifier: Modifier = Modifier,
    numberHidden: Boolean = false,
    minutesAlpha: Float = 1f,
) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            // invisible placeholder reserves the number's space; the real one is
            // pinned above so it stays put while pages slide
            LineNumber(route.shortName, color, Modifier.alpha(if (numberHidden) 0f else 1f))
            Text(
                text = stringResource(R.string.schedules_departs_from),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(BusuIcons.StopDot, null, Modifier.size(16.dp), tint = color)
                Text(
                    text = direction.boardStop,
                    style = MaterialTheme.typography.titleLarge,
                    color = color,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.width(DS.Space.s))
        BoardCountdown(
            minutes = direction.next(nowMinutes)?.let { (it.minutesOfDay - nowMinutes).coerceAtLeast(0) },
            color = color,
            modifier = Modifier.alpha(minutesAlpha),
        )
    }
}

/** A board row before its line is known: a loaded row's geometry, in blocks only. */
@Composable
internal fun ScheduleRowSkeleton(index: Int) {
    Box(Modifier.fillMaxWidth().padding(vertical = DS.Space.l)) {
        SkeletonPage(index, Modifier.padding(horizontal = DS.Space.l)) {
            SkeletonLineNumber(lineNumberStyle(), capHeight = 24.dp, index = index)
        }
    }
}

/**
 * [DirectionPage]'s layout with blocks for the boarding stop and countdown —
 * under a real [number] while the line's timetable loads, or a block before
 * the line itself is known.
 */
@Composable
private fun SkeletonPage(index: Int, modifier: Modifier = Modifier, number: @Composable () -> Unit) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            number()
            SkeletonText(MaterialTheme.typography.labelMedium, height = 8.dp, width = 64.dp)
            SkeletonText(MaterialTheme.typography.titleLarge, height = 12.dp, widthFraction = Skeleton.width(index))
        }
        Spacer(Modifier.width(DS.Space.s))
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy((-2).dp)) {
            SkeletonText(
                style = CountdownValueStyle,
                height = 26.dp,
                width = if (index % 3 == 1) 26.dp else 40.dp,
                shape = RoundedCornerShape(8.dp),
            )
            SkeletonText(MaterialTheme.typography.labelMedium, height = 8.dp, width = 24.dp)
        }
    }
}

/**
 * The board's big countdown: the minutes, with their unit beneath under an hour,
 * rolling as they change; a dash and "no more today" when [minutes] is null.
 * [approximate] minutes read "~12" and "about 12 minutes".
 */
@Composable
internal fun BoardCountdown(
    minutes: Int?,
    color: Color,
    modifier: Modifier = Modifier,
    approximate: Boolean = false,
) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val resources = LocalResources.current
    val spoken = if (approximate && minutes != null) {
        stringResource(R.string.sheet_approximately, pluralStringResource(R.plurals.sheet_minutes_accessibility, minutes, minutes))
    } else {
        null
    }
    Column(
        modifier.then(if (spoken != null) Modifier.clearAndSetSemantics { contentDescription = spoken } else Modifier),
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy((-2).dp),
    ) {
        RollingNumber(
            value = minutes,
            style = CountdownValueStyle,
            color = if (minutes == null) muted else color,
            format = { value ->
                if (approximate && value != null) resources.getString(R.string.station_approximate_time, countdownValue(value)) else countdownValue(value)
            },
        )
        val unit = when {
            minutes == null -> stringResource(R.string.schedules_no_more_today)
            minutes < 60 -> pluralStringResource(R.plurals.sheet_minutes_unit, minutes)
            else -> null
        }
        if (unit != null) {
            Text(
                text = unit,
                style = MaterialTheme.typography.labelMedium,
                color = if (minutes == null) muted else color.copy(alpha = 0.7f),
            )
        }
    }
}

@Composable
private fun NoScheduleRow(route: LocalRoute, color: Color, modifier: Modifier = Modifier) {
    LoadingStateRow(route, color, modifier) {
        Text(
            text = stringResource(R.string.schedules_no_timetable_today),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.End,
        )
    }
}

@Composable
private fun LoadingStateRow(
    route: LocalRoute,
    color: Color,
    modifier: Modifier = Modifier,
    trailing: @Composable () -> Unit,
) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            LineNumber(route.shortName, color)
            Text(
                text = route.longName,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(DS.Space.m))
        trailing()
    }
}

internal val CountdownValueStyle = TextStyle(
    fontFamily = Nunito,
    fontWeight = FontWeight.ExtraBold,
    fontSize = 40.sp,
    fontFeatureSettings = "tnum",
)

@PreviewLightDark
@Composable
private fun ScheduleRouteRowPreview() {
    val route = LocalRoute(
        routeId = 1,
        agencyId = 2,
        shortName = "25",
        longName = "Bucium - Gara",
        routeType = 11,
        lastSyncedAt = 0,
    )
    val summary = remember {
        RouteScheduleSummary(
            listOf(
                DirectionSchedule(0, "Bucium", "Gara", listOf(Departure(9, 12), Departure(9, 40))),
                DirectionSchedule(1, "Gara", "Bucium", listOf(Departure(10, 30))),
            ),
        )
    }
    BusuTheme {
        Column(Modifier.background(Busu.colors.screen)) {
            ScheduleRouteRow(route, summary, isLoaded = true, nowMinutes = 9 * 60, onSelect = {})
            ScheduleRouteRow(route, RouteScheduleSummary(emptyList()), isLoaded = true, nowMinutes = 0, onSelect = {})
            ScheduleRouteRow(route, null, isLoaded = false, nowMinutes = 0, onSelect = {})
        }
    }
}
