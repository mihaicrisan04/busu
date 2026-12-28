package com.mihaicrisan.busucluj.widget

import com.mihaicrisan.busucluj.data.convex.dto.PlainSchedule
import com.mihaicrisan.busucluj.data.model.Departure
import com.mihaicrisan.busucluj.data.model.ServiceDay
import com.mihaicrisan.busucluj.data.model.toDepartures
import com.mihaicrisan.busucluj.feature.search.NaturalOrder

/**
 * Every line's timetable as the widgets read it: offline, from the schedules the
 * app saved ([WidgetTimetables]). Twin of iOS `WidgetTimetable`.
 */
data class WidgetTimetable(
    val lines: List<Line>,
    /** Favorite line names, newest first: the pickers list them first and unset widgets fall back on them. */
    val favorites: List<String> = emptyList(),
) {
    /** One line and its two terminals, in scraped order (in, then out). */
    data class Line(val shortName: String, val terminals: List<Terminal>)

    /** Departures from one terminal, per service day. */
    data class Terminal(val name: String, val departures: Map<ServiceDay, List<Departure>>) {
        fun departures(day: ServiceDay): List<Departure> = departures[day].orEmpty()
    }

    fun line(shortName: String): Line? = lines.firstOrNull { it.shortName == shortName }

    /** Favorites first, then every other line in natural order (2, 9, 24B, 35). */
    val pickerOrder: List<Line>
        get() = favorites.mapNotNull(::line) +
            lines.filter { it.shortName !in favorites }.sortedWith(compareBy(NaturalOrder) { it.shortName })

    /**
     * The picked lines, with unpicked slots filled by the newest favorites not
     * already on the board, then by [DEFAULT_LINE].
     */
    fun lines(picked: List<String?>): List<Line> {
        val fallbacks = if (DEFAULT_LINE in favorites) favorites else favorites + DEFAULT_LINE
        val spare = fallbacks.filter { it !in picked }.iterator()
        return picked.mapNotNull { it ?: spare.nextOrNull() }.mapNotNull(::line)
    }

    companion object {
        /** What a widget shows before you pick a line or have a favorite: one of Cluj's busiest lines. */
        const val DEFAULT_LINE = "25"

        /** Folds per-day rows into one entry per line, named by its earliest service day. */
        fun lines(rows: List<PlainSchedule>): List<Line> = rows.groupBy { it.routeShortName }.map { (name, days) ->
            val first = days.minBy { row -> ServiceDay.entries.indexOfFirst { it.raw == row.serviceDay } }
            Line(
                shortName = name,
                terminals = listOf(
                    Terminal(first.inStopName, days.byServiceDay { it.inDepartures }),
                    Terminal(first.outStopName, days.byServiceDay { it.outDepartures }),
                ),
            )
        }

        private fun List<PlainSchedule>.byServiceDay(departures: (PlainSchedule) -> List<String>) =
            mapNotNull { row -> ServiceDay.entries.firstOrNull { it.raw == row.serviceDay }?.let { it to departures(row) } }
                .distinctBy { it.first }
                .associate { (day, times) -> day to times.toDepartures() }
    }
}

private fun <T> Iterator<T>.nextOrNull(): T? = if (hasNext()) next() else null
