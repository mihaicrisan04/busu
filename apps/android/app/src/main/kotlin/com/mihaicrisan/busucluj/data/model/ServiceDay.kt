package com.mihaicrisan.busucluj.data.model

import com.mihaicrisan.busucluj.data.City
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime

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
         * The timetable that runs on service [date]. For now, use
         * `ServiceClock.now().day`: after midnight it's still the evening's.
         * (CTP runs the Sunday timetable on public holidays; the CSVs don't say
         * which days those are, so they read as their weekday.)
         */
        fun of(date: LocalDate): ServiceDay = when (date.dayOfWeek) {
            DayOfWeek.SUNDAY -> SUNDAY
            DayOfWeek.SATURDAY -> SATURDAY
            else -> WEEKDAY
        }
    }
}

/** A service day runs 03:00 → 03:00: earlier times are the night after, past 24:00. Backend `SERVICE_DAY_START_MINUTES`. */
const val SERVICE_DAY_START_MINUTES = 3 * 60

private const val DAY_MINUTES = 24 * 60

/** Minutes into the service day of a clock time: 00:05 reads 1445. */
fun serviceMinutes(hour: Int, minute: Int): Int =
    (hour * 60 + minute).let { if (it < SERVICE_DAY_START_MINUTES) it + DAY_MINUTES else it }

/**
 * Where a moment sits on the timetable: the service [date] it belongs to, its
 * [day] and the [minute] into it. At 00:20 on a Tuesday that is Monday's
 * weekday timetable at 1460. Twin of the backend's `serviceClock`.
 */
data class ServiceClock(val date: LocalDate, val minute: Int) {
    val day: ServiceDay get() = ServiceDay.of(date)

    companion object {
        fun at(time: LocalDateTime): ServiceClock {
            val minute = serviceMinutes(time.hour, time.minute)
            val date = if (minute >= DAY_MINUTES) time.toLocalDate().minusDays(1) else time.toLocalDate()
            return ServiceClock(date, minute)
        }

        fun at(instant: Instant): ServiceClock = at(LocalDateTime.ofInstant(instant, City.zone))

        /** Now on Cluj's clock. */
        fun now(): ServiceClock = at(Instant.now())
    }
}

/** One "HH:MM" departure. [hour] stays the clock's, for labels and grouping; order and comparisons read [serviceMinutes]. */
data class Departure(val hour: Int, val minute: Int) {
    val serviceMinutes: Int get() = serviceMinutes(hour, minute)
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

/** Parse raw "HH:MM" strings into [Departure]s in service order: the night's runs after the evening's. */
fun List<String>.toDepartures(): List<Departure> =
    mapNotNull(::parseDeparture).sortedBy { it.serviceMinutes }
