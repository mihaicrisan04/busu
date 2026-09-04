package com.mihaicrisan.busucluj.feature.map.sheet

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
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import com.mihaicrisan.busucluj.R
import com.mihaicrisan.busucluj.data.convex.dto.PlainSchedule
import com.mihaicrisan.busucluj.data.model.Departure
import com.mihaicrisan.busucluj.data.model.ServiceDay
import com.mihaicrisan.busucluj.design.Busu
import com.mihaicrisan.busucluj.design.BusuTheme
import com.mihaicrisan.busucluj.design.DS
import com.mihaicrisan.busucluj.design.LeadInSubtitle
import com.mihaicrisan.busucluj.design.LineChip
import com.mihaicrisan.busucluj.design.TransitMode

private val HourColumnWidth = 52.dp

/**
 * The printed-timetable block: a day switcher (Mon–Fri / Sat / Sun) over a bordered
 * grid of hour → that hour's departure minutes. On today's tab, passed departures
 * are dimmed and the next one is highlighted. Each hour is its own lazy row.
 */
/** Hour rows follow the timetable title and the column legend. */
internal const val TimetableHourRowsOffset = 2

internal fun LazyListScope.timetableSection(
    schedule: List<PlainSchedule>,
    directionId: Int,
    shortName: String,
    mode: TransitMode,
    color: Color,
    day: ServiceDay,
    onDayChange: (ServiceDay) -> Unit,
) {
    item(key = "timetable-header") {
        Column(verticalArrangement = Arrangement.spacedBy(DS.Space.card)) {
            Column(verticalArrangement = Arrangement.spacedBy(DS.Space.xs)) {
                SectionTitle(stringResource(R.string.sheet_timetable))
                LeadInSubtitle {
                    Text(stringResource(R.string.sheet_the_next))
                    LineChip(shortName = shortName, mode = mode, color = color)
                    Text(stringResource(R.string.sheet_leaves_at))
                }
            }
            ServiceDayTabs(day = day, color = color, onDayChange = onDayChange)
        }
    }

    val departures = schedule.forDay(day)?.departures(directionId)
    if (departures == null || departures.isEmpty()) {
        item(key = "timetable-empty") {
            TimetableEmptyState(
                text = if (departures == null) {
                    stringResource(R.string.sheet_no_service_on, stringResource(day.labelRes))
                } else {
                    stringResource(R.string.sheet_no_departures)
                },
            )
        }
        return
    }

    val byHour = departures.groupBy { it.hour }.toSortedMap().toList()
    item(key = "timetable-columns") { TimetableColumnHeader(color) }
    items(byHour, key = { (hour, _) -> "hour-$hour" }) { (hour, minutes) ->
        HourRow(
            hour = hour,
            minutes = minutes,
            color = color,
            isToday = day == ServiceDay.current(),
            isLast = hour == byHour.last().first,
        )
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

/** "Hour | Minutes" legend — the grid doesn't read as one without it. */
@Composable
private fun TimetableColumnHeader(color: Color) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(28.dp)
            .tableCell(isFirst = true, isLast = false),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.sheet_hour).uppercase(),
            modifier = Modifier
                .width(HourColumnWidth)
                .background(color.copy(alpha = 0.12f))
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
    }
}

@Composable
private fun HourRow(
    hour: Int,
    minutes: List<Departure>,
    color: Color,
    isToday: Boolean,
    isLast: Boolean,
) {
    val now = rememberMinuteOfDay()
    val nextMinute = if (isToday) minutes.firstOrNull { it.minutesOfDay >= now } else null
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 46.dp)
            .tableCell(isFirst = false, isLast = isLast),
    ) {
        Text(
            text = "%02d".format(hour),
            modifier = Modifier
                .width(HourColumnWidth)
                .background(color.copy(alpha = 0.12f))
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
                    isNext = departure === nextMinute,
                )
            }
        }
    }
}

@Composable
private fun MinuteCell(departure: Departure, color: Color, isPast: Boolean, isNext: Boolean) {
    Text(
        text = "%02d".format(departure.minute),
        modifier = Modifier
            .alpha(if (isPast) 0.3f else 1f)
            .then(if (isNext) Modifier.background(color, CircleShape) else Modifier)
            .padding(horizontal = if (isNext) 8.dp else 0.dp, vertical = 3.dp),
        style = MaterialTheme.typography.bodyLarge,
        fontWeight = if (isNext) FontWeight.ExtraBold else FontWeight.Medium,
        color = if (isNext) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
    )
}

@Composable
private fun TimetableEmptyState(text: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = DS.Space.l),
        horizontalArrangement = Arrangement.spacedBy(DS.Space.s, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_sheet_clock),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * One cell of the bordered grid: the card interior with hairline sides, a divider
 * on top and a closing line under the final row, so consecutive lazy rows read as
 * a single framed table.
 */
@Composable
private fun Modifier.tableCell(isFirst: Boolean, isLast: Boolean): Modifier {
    val border = Busu.colors.cardBorder
    val interior = Busu.colors.cardInterior
    val radius = DS.Radii.card
    val shape: Shape = when {
        isFirst && isLast -> RoundedCornerShape(radius)
        isFirst -> RoundedCornerShape(topStart = radius, topEnd = radius)
        isLast -> RoundedCornerShape(bottomStart = radius, bottomEnd = radius)
        else -> RectangleShape
    }
    return clip(shape)
        .background(interior)
        .drawBehind {
            val line = 1.dp.toPx()
            drawRect(border, Offset.Zero, Size(line, size.height))
            drawRect(border, Offset(size.width - line, 0f), Size(line, size.height))
            drawRect(border, Offset.Zero, Size(size.width, line))
            if (isLast) {
                drawRect(border, Offset(0f, size.height - line), Size(size.width, line))
            }
        }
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
        val color = Busu.colors.trolleybus
        LazyColumn(
            modifier = Modifier.background(Busu.colors.screen).padding(DS.Space.l),
            verticalArrangement = Arrangement.spacedBy(0.dp),
        ) {
            timetableSection(
                schedule = previewSchedule,
                directionId = 0,
                shortName = "31",
                mode = TransitMode.TROLLEYBUS,
                color = color,
                day = day,
                onDayChange = { day = it },
            )
        }
    }
}
