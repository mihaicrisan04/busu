package com.mihaicrisan.busucluj.feature.map.sheet

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import com.mihaicrisan.busucluj.R
import com.mihaicrisan.busucluj.data.convex.dto.PlainSchedule
import com.mihaicrisan.busucluj.data.model.ServiceDay
import com.mihaicrisan.busucluj.design.Busu
import com.mihaicrisan.busucluj.design.BusuTheme
import com.mihaicrisan.busucluj.design.CircleButton
import com.mihaicrisan.busucluj.design.DS
import com.mihaicrisan.busucluj.design.FavoriteStarButton
import com.mihaicrisan.busucluj.design.SkeletonBlock
import com.mihaicrisan.busucluj.design.TransitMode
import com.mihaicrisan.busucluj.design.rememberAnimationsEnabled
import com.mihaicrisan.busucluj.feature.status.DayOffStatus
import com.mihaicrisan.busucluj.feature.status.NoTimetableStatus
import com.mihaicrisan.busucluj.feature.tips.AppTip
import com.mihaicrisan.busucluj.feature.tips.TipAnchor
import com.mihaicrisan.busucluj.feature.tips.TipPlacement
import com.mihaicrisan.busucluj.feature.tips.rememberLineActionTip

/**
 * The line's timetable: the title row (swap, favourite) always renders; a line
 * with no published timetable gets a calm note in its place. Under the title,
 * the day switcher drives a drum per direction ([directions], in order). The
 * drums keep the time of day across days: [anchors] (direction → minute,
 * missing = follows now) are read only inside the timetable, so a fling
 * recomposes nothing above it; without them the section keeps its own (the
 * state gallery).
 */
internal fun LazyListScope.timetableSection(
    schedule: List<PlainSchedule>,
    isLoading: Boolean,
    directionId: Int,
    directions: List<TimetableDirection>,
    shortName: String,
    color: Color,
    day: ServiceDay,
    isFavorite: Boolean,
    onDayChange: (ServiceDay) -> Unit,
    onToggleFavorite: () -> Unit,
    onSelectDirection: (Int) -> Unit,
    anchors: (() -> Map<Int, Int>)? = null,
    onAnchorsChange: (Map<Int, Int>) -> Unit = {},
) {
    val hasNoTimetable = schedule.isEmpty() && !isLoading
    item(key = "timetable-header") {
        Column(
            modifier = Modifier.padding(horizontal = DS.Space.l),
            verticalArrangement = Arrangement.spacedBy(DS.Space.card),
        ) {
            TimetableTitleRow(
                color = color,
                otherDirection = directions.firstOrNull { it.id != directionId }?.id,
                isFavorite = isFavorite,
                isLoading = isLoading,
                onSelectDirection = onSelectDirection,
                onToggleFavorite = onToggleFavorite,
            )
            if (!hasNoTimetable) {
                Crossfade(schedule.isEmpty(), animationSpec = DS.Motion.fade(), label = "timetable loading") { loading ->
                    if (loading) {
                        WheelsSkeleton(columns = directions.size.coerceAtLeast(1))
                    } else {
                        WheelsTimetable(
                            schedule = schedule,
                            directionId = directionId,
                            directions = directions,
                            shortName = shortName,
                            color = color,
                            day = day,
                            anchors = anchors,
                            onDayChange = onDayChange,
                            onAnchorsChange = onAnchorsChange,
                            onSelectDirection = onSelectDirection,
                        )
                    }
                }
            }
        }
    }
    if (hasNoTimetable) item(key = "timetable-none") { NoTimetableStatus() }
}

private val DayTabsHeight = 40.dp

/** The wheels sit this far under the day switcher. */
private val WheelsGap = DS.Space.l

/** The day-off note waits for the drums to spin out before it fades in. */
private const val DayOffDelayMs = 300

/** Anchors survive the sheet going under another screen: direction → minute pairs. */
internal val TimetableAnchorsSaver: Saver<Map<Int, Int>, ArrayList<IntArray>> = Saver(
    save = { anchors -> anchors.mapTo(ArrayList()) { (direction, minute) -> intArrayOf(direction, minute) } },
    restore = { saved -> saved.associate { it[0] to it[1] } },
)

/**
 * The timetable under the title row: the day switcher, a drum per direction,
 * or the "doesn't run" note in their place at their height, so Stops don't
 * jump. Owns the rules for writing anchors: a fling moves its own drum's.
 */
@Composable
private fun WheelsTimetable(
    schedule: List<PlainSchedule>,
    directionId: Int,
    directions: List<TimetableDirection>,
    shortName: String,
    color: Color,
    day: ServiceDay,
    anchors: (() -> Map<Int, Int>)?,
    onDayChange: (ServiceDay) -> Unit,
    onAnchorsChange: (Map<Int, Int>) -> Unit,
    onSelectDirection: (Int) -> Unit,
) {
    val days = remember(schedule) { TimetableDays(schedule) }
    var ownAnchors by remember { mutableStateOf(emptyMap<Int, Int>()) }
    fun anchorsNow(): Map<Int, Int> = anchors?.invoke() ?: ownAnchors
    fun write(moved: Map<Int, Int>) {
        if (moved == anchorsNow()) return
        if (anchors != null) onAnchorsChange(moved) else ownAnchors = moved
    }

    val clock = rememberServiceClock()
    val now = clock.minute
    val today = clock.day
    val isToday = day == today
    val isOff = !days.runs(day)
    val dimBefore = if (isToday) now else null
    val resting = anchorsNow()
    val fallingBack = directions.size == 1
    val columns = directions.map { direction ->
        val departures = days.departures(day, direction.id, fallingBack)
        val todays = days.departures(today, direction.id, fallingBack)
        val todayNext = TimetableAnchor.nextIndex(todays, now)?.let { todays[it].serviceMinutes }
        DrumColumn(
            direction = direction,
            departures = departures,
            resting = TimetableAnchor.restingIndex(departures, resting[direction.id], isToday, now, todayNext),
        )
    }

    val animate = rememberAnimationsEnabled()
    val wheels by animateFloatAsState(
        targetValue = if (isOff) 0f else 1f,
        animationSpec = when {
            !animate -> tween(DrumMotion.CROSSFADE_MS)
            isOff -> tween(DrumMotion.TICKS_MS, delayMillis = DayOffDelayMs)
            else -> tween(DrumMotion.TICKS_MS)
        },
        label = "wheels",
    )
    Column {
        DaySwitcher(day = day, onDayChange = onDayChange)
        Spacer(Modifier.height(WheelsGap))
        // the note sits centred where the drums were, so Stops stay put
        Box(contentAlignment = Alignment.Center) {
            Column(
                Modifier
                    .graphicsLayer { alpha = wheels }
                    .then(if (isOff) Modifier.clearAndSetSemantics {} else Modifier),
            ) {
                DepartureDrums(
                    columns = columns,
                    day = day,
                    dayLabel = stringResource(day.labelRes),
                    dimBefore = dimBefore,
                    isOff = isOff,
                    selected = directionId,
                    color = color,
                    onSelect = onSelectDirection,
                    onFling = { direction, minute -> write(anchorsNow() + (direction to minute)) },
                    onAdjust = { direction, minute -> write(anchorsNow() + (direction to minute)) },
                )
            }
            DayOffNote(offDay = day.takeIf { isOff }, animate = animate) { offDay ->
                DayOffStatus(line = shortName, day = offDay, runsOn = days.runsOn, onShow = onDayChange)
            }
        }
    }
}

/**
 * The day-off note for [offDay] (null while the line runs): it fades in once the
 * drums have spun out, and fades out as the wheels come back, still naming the
 * day it was shown for. Centred in the room the drums leave.
 */
@Composable
private fun DayOffNote(offDay: ServiceDay?, animate: Boolean, content: @Composable (ServiceDay) -> Unit) {
    AnimatedContent(
        targetState = offDay,
        contentAlignment = Alignment.Center,
        contentKey = { it != null },
        transitionSpec = {
            val enter = if (animate) tween<Float>(DrumMotion.TICKS_MS, delayMillis = DayOffDelayMs) else tween(DrumMotion.CROSSFADE_MS)
            fadeIn(enter) togetherWith fadeOut(tween(if (animate) DrumMotion.TICKS_MS else DrumMotion.CROSSFADE_MS))
        },
        label = "day off",
    ) { day -> if (day != null) content(day) }
}

/**
 * Mon–Fri / Sat / Sun as Material 3 segmented buttons over the drums: the
 * selected one tonal with a check, the others outlined.
 */
@Composable
internal fun DaySwitcher(day: ServiceDay, onDayChange: (ServiceDay) -> Unit) {
    val primary = MaterialTheme.colorScheme.primary
    val outline = MaterialTheme.colorScheme.outline
    val dark = Busu.colors.isDark
    val colors = SegmentedButtonDefaults.colors(
        activeContainerColor = primary.copy(alpha = if (dark) 0.24f else 0.15f),
        activeContentColor = if (dark) primary else Busu.colors.deep,
        activeBorderColor = outline,
        inactiveContainerColor = Color.Transparent,
        inactiveContentColor = MaterialTheme.colorScheme.onSurface,
        inactiveBorderColor = outline,
    )
    val style = MaterialTheme.typography.labelLarge
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        ServiceDay.entries.forEachIndexed { index, option ->
            val selected = option == day
            SegmentedButton(
                selected = selected,
                onClick = { onDayChange(option) },
                shape = SegmentedButtonDefaults.itemShape(index, ServiceDay.entries.size),
                colors = colors,
            ) {
                Text(
                    text = stringResource(option.labelRes),
                    style = style,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false,
                    autoSize = TextAutoSize.StepBased(minFontSize = style.fontSize * 0.75f, maxFontSize = style.fontSize),
                )
            }
        }
    }
}

/** The switcher and drums in blocks while the timetable loads, laid out where they'll land. */
@Composable
private fun WheelsSkeleton(columns: Int) {
    Column {
        SkeletonBlock(Modifier.fillMaxWidth().height(DayTabsHeight), CircleShape)
        Spacer(Modifier.height(WheelsGap))
        DepartureWheelSkeleton(columns = columns, rows = DayStrip.ROWS, scalesWithFont = true)
    }
}

/** "Timetable", then swap (when the line runs both ways) and favourite. */
@Composable
private fun TimetableTitleRow(
    color: Color,
    otherDirection: Int?,
    isFavorite: Boolean,
    isLoading: Boolean,
    onSelectDirection: (Int) -> Unit,
    onToggleFavorite: () -> Unit,
) {
    // the swap button is only known once the line has loaded
    val taught = rememberLineActionTip(hasSwap = otherDirection != null).takeUnless { isLoading }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DS.Space.xs)) {
        SectionTitle(stringResource(R.string.sheet_timetable), Modifier.weight(1f))
        if (otherDirection != null) {
            TipAnchor(AppTip.DIRECTION, placement = TipPlacement.BESIDE, active = taught == AppTip.DIRECTION) {
                CircleButton(
                    onClick = { onSelectDirection(otherDirection) },
                    contentDescription = stringResource(R.string.sheet_swap_direction),
                    contentColor = color,
                ) { ActionGlyph(R.drawable.ic_sheet_swap_vertical) }
            }
        }
        TipAnchor(AppTip.FAVORITE, placement = TipPlacement.BESIDE, active = taught == AppTip.FAVORITE && !isFavorite) {
            FavoriteStarButton(isFavorite = isFavorite, outline = color, onToggle = onToggleFavorite)
        }
    }
}

@Composable
private fun ActionGlyph(iconRes: Int) {
    Icon(painter = painterResource(iconRes), contentDescription = null, modifier = Modifier.size(20.dp))
}

private val ServiceDay.labelRes: Int
    get() = when (this) {
        ServiceDay.WEEKDAY -> R.string.sheet_day_weekday
        ServiceDay.SATURDAY -> R.string.sheet_day_saturday
        ServiceDay.SUNDAY -> R.string.sheet_day_sunday
    }

@PreviewLightDark
@Composable
private fun TimetablePreview() {
    BusuTheme {
        var day by remember { mutableStateOf(ServiceDay.WEEKDAY) }
        var isFavorite by remember { mutableStateOf(false) }
        var direction by remember { mutableIntStateOf(0) }
        val color = Busu.colors.forLine(TransitMode.TROLLEYBUS, "31")
        LazyColumn(
            modifier = Modifier.background(Busu.colors.screen).padding(vertical = DS.Space.l),
        ) {
            timetableSection(
                schedule = previewSchedule,
                isLoading = false,
                directionId = direction,
                directions = previewDirections,
                shortName = "31",
                color = color,
                day = day,
                isFavorite = isFavorite,
                onDayChange = { day = it },
                onToggleFavorite = { isFavorite = !isFavorite },
                onSelectDirection = { direction = it },
            )
        }
    }
}
