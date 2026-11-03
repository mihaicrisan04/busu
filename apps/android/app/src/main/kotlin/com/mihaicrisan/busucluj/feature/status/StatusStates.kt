package com.mihaicrisan.busucluj.feature.status

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.mihaicrisan.busucluj.R
import com.mihaicrisan.busucluj.data.model.ServiceDay
import com.mihaicrisan.busucluj.design.StatusAction
import com.mihaicrisan.busucluj.design.StatusIllustration
import com.mihaicrisan.busucluj.design.StatusStyle
import com.mihaicrisan.busucluj.design.StatusView

// Every state the app shows, one composable each, so screens and the developer
// gallery render the same copy. Twins of the iOS `StatusView` constructors.

@Composable
fun OfflineStatus(onRetry: () -> Unit, modifier: Modifier = Modifier, style: StatusStyle = StatusStyle.REGULAR) {
    StatusView(
        illustration = StatusIllustration.OFFLINE,
        title = stringResource(R.string.status_offline_title),
        message = stringResource(R.string.status_offline_message),
        action = StatusAction(stringResource(R.string.status_try_again), onRetry),
        style = style,
        modifier = modifier,
    )
}

/** [firstDeparture] is the "HH:MM" of the next morning's first bus, when known. */
@Composable
fun AsleepStatus(firstDeparture: String?, modifier: Modifier = Modifier, style: StatusStyle = StatusStyle.REGULAR) {
    StatusView(
        illustration = StatusIllustration.ASLEEP,
        title = stringResource(R.string.status_asleep_title),
        message = firstDeparture?.let { stringResource(R.string.status_asleep_first_departure, it) },
        style = style,
        modifier = modifier,
    )
}

@Composable
fun NoArrivalsStatus(modifier: Modifier = Modifier, style: StatusStyle = StatusStyle.REGULAR) {
    StatusView(
        illustration = StatusIllustration.NO_ARRIVALS,
        title = stringResource(R.string.sheet_no_buses),
        message = stringResource(R.string.sheet_no_buses_message),
        style = style,
        modifier = modifier,
    )
}

@Composable
fun NoMatchStatus(query: String, modifier: Modifier = Modifier, style: StatusStyle = StatusStyle.REGULAR) {
    StatusView(
        illustration = StatusIllustration.NO_MATCH,
        title = stringResource(R.string.search_no_line, query),
        message = stringResource(R.string.search_no_line_description),
        style = style,
        modifier = modifier,
    )
}

@Composable
fun NoStationStatus(query: String, modifier: Modifier = Modifier, style: StatusStyle = StatusStyle.REGULAR) {
    StatusView(
        illustration = StatusIllustration.NO_MATCH,
        title = stringResource(R.string.search_no_station, query),
        style = style,
        modifier = modifier,
    )
}

@Composable
fun NoFavoritesStatus(modifier: Modifier = Modifier, style: StatusStyle = StatusStyle.COMPACT) {
    StatusView(
        illustration = StatusIllustration.NO_FAVORITES,
        title = stringResource(R.string.status_no_favorites_title),
        message = stringResource(R.string.status_no_favorites_message),
        style = style,
        modifier = modifier,
    )
}

/** Lines without a scraped timetable (school, metropolitan, a few urban ones) still run live. */
@Composable
fun NoTimetableStatus(modifier: Modifier = Modifier, style: StatusStyle = StatusStyle.REGULAR) {
    StatusView(
        illustration = StatusIllustration.NO_TIMETABLE,
        title = stringResource(R.string.sheet_no_timetable),
        message = stringResource(R.string.sheet_no_timetable_live),
        style = style,
        modifier = modifier,
    )
}

@Composable
fun NoDeparturesStatus(modifier: Modifier = Modifier, style: StatusStyle = StatusStyle.COMPACT) {
    StatusView(
        illustration = StatusIllustration.NO_TIMETABLE,
        title = stringResource(R.string.sheet_no_departures),
        style = style,
        modifier = modifier,
    )
}

/**
 * The line has a timetable, just not for [day]. [runsOn] is the days it does run;
 * the action jumps to the next of them after [day].
 */
@Composable
fun DayOffStatus(
    line: String,
    day: ServiceDay,
    runsOn: List<ServiceDay>,
    onShow: (ServiceDay) -> Unit,
    modifier: Modifier = Modifier,
    style: StatusStyle = StatusStyle.REGULAR,
) {
    val days = ServiceDay.entries
    val next = (1 until days.size).map { days[(day.ordinal + it) % days.size] }.firstOrNull { it in runsOn }
    StatusView(
        illustration = StatusIllustration.DAY_OFF,
        title = stringResource(day.offTitleRes, line),
        message = runsOnMessageRes(runsOn.toSet())?.let { stringResource(it) },
        action = next?.let { StatusAction(stringResource(it.showRes)) { onShow(it) } },
        style = style,
        modifier = modifier,
    )
}

private val ServiceDay.offTitleRes: Int
    get() = when (this) {
        ServiceDay.WEEKDAY -> R.string.sheet_day_off_weekday
        ServiceDay.SATURDAY -> R.string.sheet_day_off_saturday
        ServiceDay.SUNDAY -> R.string.sheet_day_off_sunday
    }

private val ServiceDay.showRes: Int
    get() = when (this) {
        ServiceDay.WEEKDAY -> R.string.sheet_day_off_show_weekday
        ServiceDay.SATURDAY -> R.string.sheet_day_off_show_saturday
        ServiceDay.SUNDAY -> R.string.sheet_day_off_show_sunday
    }

private fun runsOnMessageRes(days: Set<ServiceDay>): Int? = when (days) {
    setOf(ServiceDay.WEEKDAY) -> R.string.sheet_runs_weekday
    setOf(ServiceDay.SATURDAY) -> R.string.sheet_runs_saturday
    setOf(ServiceDay.SUNDAY) -> R.string.sheet_runs_sunday
    setOf(ServiceDay.WEEKDAY, ServiceDay.SATURDAY) -> R.string.sheet_runs_weekday_saturday
    setOf(ServiceDay.WEEKDAY, ServiceDay.SUNDAY) -> R.string.sheet_runs_weekday_sunday
    setOf(ServiceDay.SATURDAY, ServiceDay.SUNDAY) -> R.string.sheet_runs_weekend
    else -> null
}
