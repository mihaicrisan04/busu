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
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import com.mihaicrisan.busucluj.R
import com.mihaicrisan.busucluj.data.TimetableStyle
import com.mihaicrisan.busucluj.data.convex.dto.PlainSchedule
import com.mihaicrisan.busucluj.data.model.Departure
import com.mihaicrisan.busucluj.data.model.ServiceClock
import com.mihaicrisan.busucluj.data.model.ServiceDay
import com.mihaicrisan.busucluj.design.Busu
import com.mihaicrisan.busucluj.design.BusuTheme
import com.mihaicrisan.busucluj.design.CircleButton
import com.mihaicrisan.busucluj.design.DS
import com.mihaicrisan.busucluj.design.FavoriteStarButton
import com.mihaicrisan.busucluj.design.RollingNumber
import com.mihaicrisan.busucluj.design.SegmentedPills
import com.mihaicrisan.busucluj.design.SkeletonBlock
import com.mihaicrisan.busucluj.design.SkeletonRow
import com.mihaicrisan.busucluj.design.TabularDigits
import com.mihaicrisan.busucluj.design.TransitMode
import com.mihaicrisan.busucluj.design.rememberAnimationsEnabled
import com.mihaicrisan.busucluj.devtools.rememberShowsHourRail
import com.mihaicrisan.busucluj.feature.status.DayOffStatus
import com.mihaicrisan.busucluj.feature.status.NoDeparturesStatus
import com.mihaicrisan.busucluj.feature.status.NoTimetableStatus

private val HourColumnWidth = 60.dp

/** Fits ten tabular minutes on a row of a compact phone. */
private val MinuteSpacing = 10.dp
private val HourRowMinHeight = 46.dp
private val LegendHeight = 28.dp
private val DayTabsHeight = 40.dp
private const val SkeletonHourRows = 6
private const val HairlineAlpha = 0.2f

/** The pinned "Hour | Minutes" legend — it doubles as the header divider while stuck. */
internal const val TimetableLegendKey = "timetable-columns"

/**
 * The line's timetable, in the [style] Settings → Developer picks (release
 * ships [TimetableStyle.SHIPPING]). The title row (swap, favourite) always
 * renders; a line with no published timetable gets a calm note in its place.
 * [directions] are the drums' columns, in order.
 *
 * Wheels: the day switcher drives a drum per direction, nothing under them
 * (debug builds can show the hour rail, which jumps the drums to any hour and
 * carries a Now chip back to now). The drums keep the
 * time of day across days: [anchors] (direction → minute, missing = follows now)
 * are read only inside the timetable, so a scrub recomposes nothing above it;
 * without them the section keeps its own (the state gallery).
 *
 * Classic: today's wheel for every direction, then the day switcher over a
 * grid of hour → that hour's minutes for the selected direction, with a sticky
 * legend. On today's tab, passed departures are dimmed and the next one is
 * highlighted.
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
    style: TimetableStyle = TimetableStyle.SHIPPING,
    anchors: (() -> Map<Int, Int>)? = null,
    onAnchorsChange: (Map<Int, Int>) -> Unit = {},
) {
    when (style) {
        TimetableStyle.WHEELS -> wheelsTimetableSection(
            schedule, isLoading, directionId, directions, shortName, color, day, isFavorite,
            onDayChange, onToggleFavorite, onSelectDirection, anchors, onAnchorsChange,
        )

        TimetableStyle.CLASSIC -> classicTimetableSection(
            schedule, isLoading, directionId, directions, shortName, color, day, isFavorite,
            onDayChange, onToggleFavorite, onSelectDirection,
        )
    }
}

private fun LazyListScope.wheelsTimetableSection(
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
    anchors: (() -> Map<Int, Int>)?,
    onAnchorsChange: (Map<Int, Int>) -> Unit,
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
                onSelectDirection = onSelectDirection,
                onToggleFavorite = onToggleFavorite,
            )
            if (!hasNoTimetable) {
                Crossfade(schedule.isEmpty(), animationSpec = DS.Motion.fade(), label = "timetable loading") { loading ->
                    if (loading) {
                        WheelsSkeleton(columns = directions.size.coerceAtLeast(1), showsHourRail = rememberShowsHourRail())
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

private fun LazyListScope.classicTimetableSection(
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
                onSelectDirection = onSelectDirection,
                onToggleFavorite = onToggleFavorite,
            )
            if (!hasNoTimetable) {
                Crossfade(schedule.isEmpty(), animationSpec = DS.Motion.fade(), label = "timetable loading") { loading ->
                    Column(verticalArrangement = Arrangement.spacedBy(DS.Space.card)) {
                        if (loading) {
                            DepartureWheelSkeleton(columns = directions.size.coerceAtLeast(1))
                            SkeletonBlock(Modifier.fillMaxWidth().height(DayTabsHeight), RoundedCornerShape(DS.Radii.pill))
                        } else {
                            val today = schedule.forDay(rememberServiceClock().day)
                            DepartureWheel(
                                columns = directions.map { direction ->
                                    // side by side, each wheel shows only its own column, never
                                    // the other direction's times under its terminals
                                    WheelColumn(
                                        direction = direction,
                                        departures = today?.departures(direction.id, fallingBack = directions.size == 1)
                                            .orEmpty(),
                                    )
                                },
                                selected = directionId,
                                color = color,
                                onSelect = onSelectDirection,
                            )
                            ServiceDayTabs(day = day, color = color, onDayChange = onDayChange)
                        }
                    }
                }
            }
        }
    }

    if (schedule.isEmpty()) {
        if (hasNoTimetable) {
            item(key = "timetable-none") { NoTimetableStatus() }
        } else {
            timetableSkeleton(color)
        }
        return
    }

    val departures = schedule.forDay(day)?.departures(directionId)
    if (departures == null) {
        item(key = "timetable-day-off") {
            DayOffStatus(
                line = shortName,
                day = day,
                runsOn = ServiceDay.entries.filter { schedule.forDay(it) != null },
                onShow = onDayChange,
            )
        }
        return
    }
    if (departures.isEmpty()) {
        item(key = "timetable-empty-$directionId") { NoDeparturesStatus(Modifier.padding(horizontal = DS.Space.l)) }
        return
    }

    // in service order, so the night's 00 and 01 come after 23
    val byHour = departures.groupBy { it.hour }.toList()
    val origin = directions.firstOrNull { it.id == directionId }?.origin.orEmpty()
    stickyHeader(key = TimetableLegendKey) { TimetableColumnHeader(color, origin) }
    // keyed by direction too, so a flip crossfades the grid instead of reshuffling it
    items(byHour, key = { (hour, _) -> "hour-$directionId-$hour" }) { (hour, minutes) ->
        HourRow(
            hour = hour,
            minutes = minutes,
            departures = departures,
            color = color,
            day = day,
        )
    }
    // releases the legend once the last row scrolls out, instead of pinning it
    // over the sections below
    stickyHeader(key = "timetable-columns-end") {}
}

/** The wheels sit this far under the day switcher, the rail this far under the wheels. */
private val WheelsGap = DS.Space.l
private val RailGap = DS.Space.xl

/** The day-off note waits for the drums to spin out before it fades in. */
private const val DayOffDelayMs = 300

/** Anchors survive the sheet going under another screen: direction → minute pairs. */
internal val TimetableAnchorsSaver: Saver<Map<Int, Int>, ArrayList<IntArray>> = Saver(
    save = { anchors -> anchors.mapTo(ArrayList()) { (direction, minute) -> intArrayOf(direction, minute) } },
    restore = { saved -> saved.associate { it[0] to it[1] } },
)

/**
 * The wheels-only timetable under the title row: the day switcher, a drum per
 * direction (and the hour rail in debug builds that switch it on), or the
 * "doesn't run" note in their place at their height, so Stops don't jump. Owns
 * the rules for writing anchors: a fling moves its own drum's, the rail moves
 * both, the rail's Now chip clears them.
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
    var jump by remember { mutableStateOf(DrumJump.SPRING) }
    fun anchorsNow(): Map<Int, Int> = anchors?.invoke() ?: ownAnchors
    fun write(moved: Map<Int, Int>, newJump: DrumJump? = null) {
        if (newJump != null) jump = newJump
        if (moved == anchorsNow()) return
        if (anchors != null) onAnchorsChange(moved) else ownAnchors = moved
    }

    val showsHourRail = rememberShowsHourRail()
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
    val selected = columns.firstOrNull { it.direction.id == directionId } ?: columns.firstOrNull()
    val jumpAll = { minute: Int -> write(anchorsNow() + columns.map { it.direction.id to minute }, DrumJump.SPRING) }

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
        // the note sits centred where the drums and rail were, so Stops stay put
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
                    jump = jump,
                    color = color,
                    onSelect = onSelectDirection,
                    onFling = { direction, minute -> write(anchorsNow() + (direction to minute)) },
                    onAdjust = { direction, minute -> write(anchorsNow() + (direction to minute), DrumJump.SPRING) },
                )
                if (showsHourRail) {
                    Spacer(Modifier.height(RailGap))
                    val ticks = remember(selected?.departures) { selected?.departures?.map { it.serviceMinutes }.orEmpty() }
                    HourRail(
                        range = days.rail,
                        ticks = ticks,
                        ticksKey = day to selected?.direction?.id,
                        dimBefore = dimBefore,
                        thumb = selected?.resting?.let { selected.departures[it].serviceMinutes },
                        now = now,
                        showsNow = selected?.let { TimetableAnchor.showsNow(isToday, it.departures, it.resting, now) } ?: !isToday,
                        color = color,
                        onScrub = { minute ->
                            // each anchor moves to its drum's resolved departure: one write per departure crossed
                            val moved = columns.mapNotNull { column ->
                                TimetableAnchor.landingIndex(column.departures, minute)
                                    ?.let { column.direction.id to column.departures[it].serviceMinutes }
                            }
                            write(anchorsNow() + moved, DrumJump.INSTANT)
                        },
                        onScrubEnd = { minute ->
                            // a drum with nothing to land on keeps the finger's time for other days
                            val empty = columns.filter { it.departures.isEmpty() }.map { it.direction.id to minute }
                            write(anchorsNow() + empty, DrumJump.INSTANT)
                        },
                        onTap = jumpAll,
                        onNow = {
                            write(emptyMap(), DrumJump.SPRING)
                            onDayChange(ServiceClock.now().day)
                        },
                        onStep = jumpAll,
                        modifier = Modifier.padding(bottom = DS.Space.s),
                        enabled = !isOff,
                    )
                }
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

/** The switcher, drums and (when shown) the rail in blocks while the timetable loads, laid out where they'll land. */
@Composable
private fun WheelsSkeleton(columns: Int, showsHourRail: Boolean) {
    Column {
        SkeletonBlock(Modifier.fillMaxWidth().height(DayTabsHeight), CircleShape)
        Spacer(Modifier.height(WheelsGap))
        DepartureWheelSkeleton(columns = columns, rows = DayStrip.ROWS, scalesWithFont = true)
        if (!showsHourRail) return@Column
        Spacer(Modifier.height(RailGap))
        SkeletonBlock(Modifier.fillMaxWidth().height(DS.Space.l), RoundedCornerShape(DS.Space.xs))
        Row(Modifier.fillMaxWidth().padding(top = DS.Space.s, bottom = DS.Space.s)) {
            repeat(6) {
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    SkeletonBlock(Modifier.size(width = 16.dp, height = 10.dp), RoundedCornerShape(3.dp))
                }
            }
        }
    }
}

/** "Timetable", then swap (when the line runs both ways) and favourite. */
@Composable
private fun TimetableTitleRow(
    color: Color,
    otherDirection: Int?,
    isFavorite: Boolean,
    onSelectDirection: (Int) -> Unit,
    onToggleFavorite: () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DS.Space.xs)) {
        SectionTitle(stringResource(R.string.sheet_timetable), Modifier.weight(1f))
        if (otherDirection != null) {
            CircleButton(
                onClick = { onSelectDirection(otherDirection) },
                contentDescription = stringResource(R.string.sheet_swap_direction),
                contentColor = color,
            ) { ActionGlyph(R.drawable.ic_sheet_swap_vertical) }
        }
        FavoriteStarButton(isFavorite = isFavorite, outline = color, onToggle = onToggleFavorite)
    }
}

@Composable
private fun ActionGlyph(iconRes: Int) {
    Icon(painter = painterResource(iconRes), contentDescription = null, modifier = Modifier.size(20.dp))
}

/** The legend and hour rows in blocks while the timetable loads, laid out where they'll land. */
private fun LazyListScope.timetableSkeleton(color: Color) {
    item(key = "timetable-skeleton-legend") {
        Box(Modifier.fillMaxWidth().height(LegendHeight).tableRow(color))
    }
    items(SkeletonHourRows, key = { "timetable-skeleton-$it" }) { index ->
        SkeletonRow(index) {
            Row(
                modifier = Modifier.fillMaxWidth().height(HourRowMinHeight).tableRow(color),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.width(HourColumnWidth), contentAlignment = Alignment.Center) {
                    SkeletonBlock(Modifier.size(width = 26.dp, height = 16.dp), RoundedCornerShape(5.dp))
                }
                Row(
                    modifier = Modifier.padding(horizontal = DS.Space.card),
                    horizontalArrangement = Arrangement.spacedBy(DS.Space.m),
                ) {
                    repeat(3 + index % 4) {
                        SkeletonBlock(Modifier.size(width = 20.dp, height = 12.dp), RoundedCornerShape(4.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun ServiceDayTabs(day: ServiceDay, color: Color, onDayChange: (ServiceDay) -> Unit) {
    SegmentedPills(
        options = ServiceDay.entries,
        selected = day,
        color = color,
        label = { stringResource(it.labelRes) },
        onSelect = onDayChange,
    )
}

/**
 * "Hour | Minutes" legend — the grid doesn't read as one without it — with where
 * the departures leave from on the right. Opaque sheet background so rows vanish
 * under it while stuck.
 */
@Composable
private fun TimetableColumnHeader(color: Color, origin: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(LegendHeight)
            .background(Busu.colors.screen)
            .tableRow(color),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.sheet_hour).uppercase(),
            modifier = Modifier
                .width(HourColumnWidth)
                .padding(vertical = DS.Space.xs),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Text(
            text = stringResource(R.string.sheet_minutes).uppercase(),
            modifier = Modifier.padding(horizontal = DS.Space.card),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = "$origin →".uppercase(),
            modifier = Modifier.weight(1f).padding(end = DS.Space.l),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = color,
            textAlign = TextAlign.End,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun HourRow(
    hour: Int,
    minutes: List<Departure>,
    departures: List<Departure>,
    color: Color,
    day: ServiceDay,
) {
    val clock = rememberServiceClock()
    val isToday = day == clock.day
    val now = clock.minute
    val next = if (isToday) departures.firstOrNull { it.serviceMinutes >= now } else null
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = HourRowMinHeight)
            .tableRow(color),
    ) {
        Text(
            text = "%02d".format(hour),
            modifier = Modifier
                .width(HourColumnWidth)
                .align(Alignment.CenterVertically)
                .padding(vertical = DS.Space.m),
            style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = TabularDigits),
            color = color,
            textAlign = TextAlign.Center,
        )
        FlowRow(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = DS.Space.card, vertical = DS.Space.m),
            horizontalArrangement = Arrangement.spacedBy(MinuteSpacing),
            verticalArrangement = Arrangement.spacedBy(DS.Space.xs),
        ) {
            minutes.forEach { departure ->
                MinuteCell(
                    departure = departure,
                    color = color,
                    isPast = isToday && departure.serviceMinutes < now,
                    isNext = departure === next,
                )
            }
        }
    }
}

/** Cells are keyed by position in the hour row, so a changed time rolls in place
 *  when the fresh timetable replaces the cached one. */
@Composable
private fun MinuteCell(departure: Departure, color: Color, isPast: Boolean, isNext: Boolean) {
    RollingNumber(
        value = departure.minute,
        modifier = Modifier
            .alpha(if (isPast) 0.3f else 1f)
            .then(if (isNext) Modifier.background(color, CircleShape) else Modifier)
            .padding(horizontal = if (isNext) 8.dp else 0.dp, vertical = 3.dp),
    ) { minute ->
        Text(
            text = "%02d".format(minute),
            style = MaterialTheme.typography.bodyLarge.copy(fontFeatureSettings = TabularDigits),
            fontWeight = if (isNext) FontWeight.ExtraBold else FontWeight.Medium,
            color = if (isNext) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
        )
    }
}

/**
 * One full-bleed row of the grid: a route-tinted hairline under it (so the legend
 * and every row are separated) and a vertical divider after the hour column, so
 * consecutive lazy rows read as one table on the sheet background.
 */
private fun Modifier.tableRow(color: Color): Modifier = drawBehind {
    val hairline = color.copy(alpha = HairlineAlpha)
    val line = 1.dp.toPx()
    drawRect(hairline, Offset(HourColumnWidth.toPx(), 0f), Size(line, size.height))
    drawRect(hairline, Offset(0f, size.height - line), Size(size.width, line))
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
