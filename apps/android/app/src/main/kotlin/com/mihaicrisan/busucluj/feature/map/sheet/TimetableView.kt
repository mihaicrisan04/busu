package com.mihaicrisan.busucluj.feature.map.sheet

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import com.mihaicrisan.busucluj.R
import com.mihaicrisan.busucluj.data.convex.dto.PlainSchedule
import com.mihaicrisan.busucluj.data.model.Departure
import com.mihaicrisan.busucluj.data.model.ServiceDay
import com.mihaicrisan.busucluj.design.Busu
import com.mihaicrisan.busucluj.design.BusuTheme
import com.mihaicrisan.busucluj.design.CircleButton
import com.mihaicrisan.busucluj.design.DS
import com.mihaicrisan.busucluj.design.FavoriteStarButton
import com.mihaicrisan.busucluj.design.SkeletonBlock
import com.mihaicrisan.busucluj.design.SkeletonRow
import com.mihaicrisan.busucluj.feature.status.DayOffStatus
import com.mihaicrisan.busucluj.feature.status.NoDeparturesStatus
import com.mihaicrisan.busucluj.feature.status.NoTimetableStatus

private val HourColumnWidth = 60.dp
private val HourRowMinHeight = 46.dp
private val LegendHeight = 28.dp
private val DayTabsHeight = 40.dp
private const val SkeletonHourRows = 6
private const val HairlineAlpha = 0.2f

/** The pinned "Hour | Minutes" legend — it doubles as the header divider while stuck. */
internal const val TimetableLegendKey = "timetable-columns"

/**
 * The line's timetable: a title row carrying the line's actions (swap, view on
 * map, favourite), today's departure wheel for every direction, then a day
 * switcher (Mon–Fri / Sat / Sun) over a grid of hour → that hour's departure
 * minutes for the selected direction. The grid bleeds full width — route-tinted
 * hairlines run edge to edge — while the title, wheel and tabs keep the sheet
 * inset. The column legend sticks to the top while the rows scroll under it. On
 * today's tab, passed departures are dimmed and the next one is highlighted.
 * The title row always renders; a line with no published timetable gets a calm
 * note in place of the wheel, tabs and grid. [directions] are the wheel's
 * columns, in order.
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
    onShowMap: (() -> Unit)?,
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
                onShowMap = onShowMap,
                onToggleFavorite = onToggleFavorite,
            )
            if (!hasNoTimetable) {
                Crossfade(schedule.isEmpty(), animationSpec = DS.Motion.fade(), label = "timetable loading") { loading ->
                    Column(verticalArrangement = Arrangement.spacedBy(DS.Space.card)) {
                        if (loading) {
                            DepartureWheelSkeleton(columns = directions.size.coerceAtLeast(1))
                            SkeletonBlock(Modifier.fillMaxWidth().height(DayTabsHeight), RoundedCornerShape(DS.Radii.pill))
                        } else {
                            val today = schedule.forDay(ServiceDay.current())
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

    val byHour = departures.groupBy { it.hour }.toSortedMap().toList()
    val origin = directions.firstOrNull { it.id == directionId }?.origin.orEmpty()
    stickyHeader(key = TimetableLegendKey) { TimetableColumnHeader(color, origin) }
    // keyed by direction too, so a flip crossfades the grid instead of reshuffling it
    items(byHour, key = { (hour, _) -> "hour-$directionId-$hour" }) { (hour, minutes) ->
        HourRow(
            hour = hour,
            minutes = minutes,
            departures = departures,
            color = color,
            isToday = day == ServiceDay.current(),
        )
    }
    // releases the legend once the last row scrolls out, instead of pinning it
    // over the sections below
    stickyHeader(key = "timetable-columns-end") {}
}

/** "Timetable", then swap · view on map · favourite, each when it applies. */
@Composable
private fun TimetableTitleRow(
    color: Color,
    otherDirection: Int?,
    isFavorite: Boolean,
    onSelectDirection: (Int) -> Unit,
    onShowMap: (() -> Unit)?,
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
        if (onShowMap != null) {
            CircleButton(
                onClick = onShowMap,
                contentDescription = stringResource(R.string.sheet_view_on_map),
                contentColor = color,
            ) { ActionGlyph(R.drawable.ic_sheet_map) }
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
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(DS.Radii.pill))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        ServiceDay.entries.forEach { entry ->
            val selected = entry == day
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(DS.Radii.pill))
                    .background(if (selected) color else Color.Transparent)
                    .clickable { onDayChange(entry) }
                    .padding(vertical = 7.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(entry.labelRes),
                    color = if (selected) {
                        MaterialTheme.colorScheme.onPrimary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                )
            }
        }
    }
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
    isToday: Boolean,
) {
    val now = rememberMinuteOfDay()
    val next = if (isToday) departures.firstOrNull { it.minutesOfDay >= now } else null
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
            style = MaterialTheme.typography.headlineSmall,
            color = color,
            textAlign = TextAlign.Center,
        )
        FlowRow(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = DS.Space.card, vertical = DS.Space.m),
            horizontalArrangement = Arrangement.spacedBy(DS.Space.m),
            verticalArrangement = Arrangement.spacedBy(DS.Space.xs),
        ) {
            minutes.forEach { departure ->
                MinuteCell(
                    departure = departure,
                    color = color,
                    isPast = isToday && departure.minutesOfDay < now,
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
            style = MaterialTheme.typography.bodyLarge,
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
                onShowMap = {},
            )
        }
    }
}
