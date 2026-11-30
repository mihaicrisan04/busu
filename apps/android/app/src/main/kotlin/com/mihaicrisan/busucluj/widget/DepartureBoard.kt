package com.mihaicrisan.busucluj.widget

import com.mihaicrisan.busucluj.data.model.Departure
import com.mihaicrisan.busucluj.data.model.SERVICE_DAY_START_MINUTES
import com.mihaicrisan.busucluj.data.model.ServiceClock
import com.mihaicrisan.busucluj.data.model.ServiceDay
import com.mihaicrisan.busucluj.notifications.FridayTrigger
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * What one widget column shows at a moment: the bus that just left, then the
 * ones still to come. A bus stays "next" through its own minute. The service
 * day runs 03:00 → 03:00 ([ServiceClock]), so the night's runs follow the
 * evening's. After the day's last bus the column shows the next service day's
 * first departures; on a day the terminal has none, it stays empty. Times are
 * Cluj's, whatever zone the phone is in. Twin of iOS `DepartureBoard`.
 */
data class DepartureBoard(val departed: Departure?, val upcoming: List<Departure>) {
    companion object {
        /** [rows] is the room the column has, the departed row included; with room for one row, it goes to the next bus. */
        fun at(
            terminal: WidgetTimetable.Terminal,
            time: Instant,
            rows: Int,
            zone: ZoneId = FridayTrigger.zone,
        ): DepartureBoard {
            val clock = ServiceClock.at(time.atZone(zone).toLocalDateTime())
            val today = terminal.departures(clock.day)
            val departed = today.lastOrNull { it.serviceMinutes < clock.minute }.takeIf { rows > 1 }
            val room = maxOf(rows - (if (departed == null) 0 else 1), 0)
            val remaining = today.filter { it.serviceMinutes >= clock.minute }
            val upcoming = if (remaining.isNotEmpty() || today.isEmpty()) {
                remaining.take(room)
            } else {
                terminal.departures(ServiceDay.of(clock.date.plusDays(1))).take(room)
            }
            return DepartureBoard(departed, upcoming)
        }

        /**
         * Every moment in `(start, end]` the board changes: a minute after each
         * departure (it moves to "departed"), and each new service day at 03:00.
         */
        fun changes(
            terminal: WidgetTimetable.Terminal,
            start: Instant,
            end: Instant,
            zone: ZoneId = FridayTrigger.zone,
        ): List<Instant> {
            val dates = mutableListOf<Instant>()
            var day: LocalDate = ServiceClock.at(start.atZone(zone).toLocalDateTime()).date
            fun LocalDate.at(serviceMinutes: Int) = atStartOfDay().plusMinutes(serviceMinutes.toLong()).firstInstantIn(zone)
            while (!day.at(SERVICE_DAY_START_MINUTES).isAfter(end)) {
                dates += day.at(SERVICE_DAY_START_MINUTES)
                terminal.departures(ServiceDay.of(day)).forEach { dates += day.at(it.serviceMinutes + 1) }
                day = day.plusDays(1)
            }
            // a spring-forward gap can fold a departure onto the 03:00 change
            return dates.distinct().filter { it.isAfter(start) && !it.isAfter(end) }
        }

        /** When the clocks first read this time: in a spring-forward gap, the moment they jump past it. */
        private fun LocalDateTime.firstInstantIn(zone: ZoneId): Instant {
            val transition = zone.rules.getTransition(this)
            return if (transition?.isGap == true) transition.instant else atZone(zone).toInstant()
        }
    }
}
