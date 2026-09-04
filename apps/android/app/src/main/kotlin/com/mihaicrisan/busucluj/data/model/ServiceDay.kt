package com.mihaicrisan.busucluj.data.model

import java.time.DayOfWeek
import java.time.LocalDate

/**
 * CTP service days — the three timetable tabs. Raw values match the scraped
 * `schedules.serviceDay`. Display labels live in the feature layer (they need
 * string resources).
 */
enum class ServiceDay(val raw: String) {
    WEEKDAY("lv"),
    SATURDAY("s"),
    SUNDAY("d");

    companion object {
        /**
         * Today's service day. (CTP runs the Sunday schedule on public holidays,
         * but the CSVs don't encode holidays — out of scope.)
         */
        fun current(today: LocalDate = LocalDate.now()): ServiceDay = when (today.dayOfWeek) {
            DayOfWeek.SUNDAY -> SUNDAY
            DayOfWeek.SATURDAY -> SATURDAY
            else -> WEEKDAY
        }
    }
}

/** One "HH:MM" departure, parsed for hour-grouping and past/future comparison. */
data class Departure(val hour: Int, val minute: Int) {
    val minutesOfDay: Int get() = hour * 60 + minute
    val text: String get() = "%02d:%02d".format(hour, minute)
}

/**
 * Tolerates scrambled cached cells from an old scraper bug (e.g. "15:5200", two
 * source cells merged): only the leading two minute digits count, and
 * out-of-range values are dropped rather than rendered.
 */
fun parseDeparture(raw: String): Departure? {
    val parts = raw.split(":")
    if (parts.size < 2) return null
    val hour = parts[0].toIntOrNull()?.takeIf { it in 0..23 } ?: return null
    val minute = parts[1].take(2).toIntOrNull()?.takeIf { it in 0..59 } ?: return null
    return Departure(hour, minute)
}

/** Parse + sort raw "HH:MM" strings into [Departure]s. */
fun List<String>.toDepartures(): List<Departure> =
    mapNotNull(::parseDeparture).sortedBy { it.minutesOfDay }
