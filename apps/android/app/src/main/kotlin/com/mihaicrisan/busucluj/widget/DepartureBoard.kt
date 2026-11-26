package com.mihaicrisan.busucluj.widget

import com.mihaicrisan.busucluj.data.model.Departure
import com.mihaicrisan.busucluj.data.model.ServiceDay
import com.mihaicrisan.busucluj.notifications.FridayTrigger
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * What one widget column shows at a moment: the bus that just left, then the
 * ones still to come. A bus stays "next" through its own minute. After the
 * day's last bus the column shows the next service day's first departures; on a
 * day the terminal has none, it stays empty. Times are Cluj's, whatever zone
 * the phone is in. Twin of iOS `DepartureBoard`.
 */
data class DepartureBoard(val departed: Departure?, val upcoming: List<Departure>) {
    companion object {
        /** [rows] is the room the column has, the departed row included. */
        fun at(
            terminal: WidgetTimetable.Terminal,
            time: Instant,
            rows: Int,
            zone: ZoneId = FridayTrigger.zone,
        ): DepartureBoard {
            val local = time.atZone(zone)
            val now = local.hour * 60 + local.minute
            val today = terminal.departures(ServiceDay.current(local.toLocalDate()))
            val departed = today.lastOrNull { it.minutesOfDay < now }
            val room = maxOf(rows - (if (departed == null) 0 else 1), 0)
            val remaining = today.filter { it.minutesOfDay >= now }
            val upcoming = if (remaining.isNotEmpty() || today.isEmpty()) {
                remaining.take(room)
            } else {
                terminal.departures(ServiceDay.current(local.toLocalDate().plusDays(1))).take(room)
            }
            return DepartureBoard(departed, upcoming)
        }

        /**
         * Every moment in `(start, end]` the board changes: a minute after each
         * departure (it moves to "departed"), and each midnight (new service day).
         */
        fun changes(
            terminal: WidgetTimetable.Terminal,
            start: Instant,
            end: Instant,
            zone: ZoneId = FridayTrigger.zone,
        ): List<Instant> {
            val dates = mutableListOf<Instant>()
            var day: LocalDate = start.atZone(zone).toLocalDate()
            while (!day.atStartOfDay(zone).toInstant().isAfter(end)) {
                dates += day.atStartOfDay(zone).toInstant()
                terminal.departures(ServiceDay.current(day)).forEach {
                    dates += day.atTime(it.hour, it.minute).plusMinutes(1).firstInstantIn(zone)
                }
                day = day.plusDays(1)
            }
            return dates.filter { it.isAfter(start) && !it.isAfter(end) }
        }

        /** When the clocks first read this time: in a spring-forward gap, the moment they jump past it. */
        private fun LocalDateTime.firstInstantIn(zone: ZoneId): Instant {
            val transition = zone.rules.getTransition(this)
            return if (transition?.isGap == true) transition.instant else atZone(zone).toInstant()
        }
    }
}
