package com.mihaicrisan.busucluj.station

import android.content.Context
import com.mihaicrisan.busucluj.R

/** A row's time as it reads: "6 min", "now", "~22:58" estimated or approximately scheduled, "22:58" the published departure. */
fun Context.stationTime(time: StationTimes.Time): String = when (time) {
    is StationTimes.Time.Minutes -> if (time.minutes > 0) getString(R.string.widget_minutes, time.minutes) else getString(R.string.sheet_now)
    is StationTimes.Time.Estimated -> getString(R.string.station_approximate_time, StationTimes.clockTime(time.at))
    is StationTimes.Time.Scheduled -> if (time.exact) {
        StationTimes.clockTime(time.at)
    } else {
        getString(R.string.station_approximate_time, StationTimes.clockTime(time.at))
    }
}

/** What TalkBack reads for a row. */
fun Context.stationRowDescription(row: StationTimes.Row): String = when (val time = row.time) {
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
