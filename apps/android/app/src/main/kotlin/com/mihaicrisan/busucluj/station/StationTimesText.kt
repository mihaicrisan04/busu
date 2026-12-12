package com.mihaicrisan.busucluj.station

import android.content.res.Resources
import com.mihaicrisan.busucluj.R

/** A row's time as it reads: "6 min", "now", "~22:58" estimated or approximately scheduled, "22:58" the published departure. */
fun Resources.stationTime(time: StationTimes.Time): String = when (time) {
    is StationTimes.Time.Minutes -> if (time.minutes > 0) getString(R.string.widget_minutes, time.minutes) else getString(R.string.sheet_now)
    else -> if (time.isApproximate) {
        getString(R.string.station_approximate_time, StationTimes.clockTime(time.at))
    } else {
        StationTimes.clockTime(time.at)
    }
}

/** "4m", "1h 05m", or "now": the terse ETA voice of the sheet. */
fun Resources.shortMinutes(minutes: Int): String = when {
    minutes <= 0 -> getString(R.string.sheet_now)
    minutes < 60 -> getString(R.string.sheet_minutes_short, minutes)
    else -> getString(R.string.sheet_hours_minutes_short, minutes / 60, minutes % 60)
}

/** A row's time in the sheet's terse voice: "4m" while its bus is fresh, else [stationTime]. */
fun Resources.stationRowTime(time: StationTimes.Time): String =
    if (time is StationTimes.Time.Minutes) shortMinutes(time.minutes) else stationTime(time)

/** A bus after a row's next one: "~22:58", or "22:58" for a fresh live bus or the published departure. */
fun Resources.laterTime(later: StationTimes.Later): String =
    if (later.approximate) getString(R.string.station_approximate_time, StationTimes.clockTime(later.at)) else StationTimes.clockTime(later.at)

/** A row's buses after its next one as a line: "~22:58 · 23:05", empty when there are none. */
fun Resources.laterTimes(later: List<StationTimes.Later>): String = later.joinToString(" · ") { laterTime(it) }

/** What TalkBack reads for a later bus: "at about 22:58", or "22:58". */
fun Resources.spokenLater(later: StationTimes.Later): String =
    if (later.approximate) getString(R.string.sheet_at_about, StationTimes.clockTime(later.at)) else StationTimes.clockTime(later.at)

/** What TalkBack reads for a row's next bus: "6 minutes", "arriving now", "at about 22:58"
 *  for an aging bus or an approximate pass, "22:58" for the published departure. */
fun Resources.spokenTime(time: StationTimes.Time): String = when {
    time is StationTimes.Time.Minutes -> spokenMinutes(time.minutes)
    time.isApproximate -> getString(R.string.sheet_at_about, StationTimes.clockTime(time.at))
    else -> StationTimes.clockTime(time.at)
}

/** What TalkBack reads for minutes to go: "6 minutes", or "arriving now". */
fun Resources.spokenMinutes(minutes: Int): String =
    if (minutes <= 0) getString(R.string.sheet_arriving_now) else getQuantityString(R.plurals.sheet_minutes_accessibility, minutes, minutes)

/** What TalkBack reads for a row. */
fun Resources.stationRowDescription(row: StationTimes.Row): String = when (val time = row.time) {
    is StationTimes.Time.Minutes -> if (time.minutes > 0) {
        getString(R.string.station_row_live, row.line, time.minutes)
    } else {
        getString(R.string.station_row_now, row.line)
    }
    is StationTimes.Time.Estimated -> getString(R.string.station_row_estimated, row.line, StationTimes.clockTime(time.at))
    is StationTimes.Time.Scheduled -> getString(
        if (time.exact) R.string.station_row_scheduled else R.string.station_row_scheduled_approximate,
        row.line,
        StationTimes.clockTime(time.at),
    )
}
