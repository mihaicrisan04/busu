package com.mihaicrisan.busucluj.widget

import com.mihaicrisan.busucluj.data.model.Departure
import com.mihaicrisan.busucluj.data.model.ServiceDay
import com.mihaicrisan.busucluj.data.model.toDepartures
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DepartureBoardTest {
    private val zone = ZoneId.of("Europe/Bucharest")

    /** Weekdays through the afternoon, two Saturday runs, nothing on Sunday. */
    private val terminal = WidgetTimetable.Terminal(
        name = "Disp. Zorilor",
        departures = mapOf(
            ServiceDay.WEEKDAY to listOf("05:00", "14:12", "14:18", "14:24", "14:30", "22:46").toDepartures(),
            ServiceDay.SATURDAY to listOf("06:00", "06:30").toDepartures(),
            ServiceDay.SUNDAY to emptyList(),
        ),
    )

    /** 2026-10-29 is a Thursday, 2026-11-01 a Sunday. */
    private fun date(day: Int, hour: Int, minute: Int, second: Int = 0, month: Int = 10): Instant =
        ZonedDateTime.of(2026, month, day, hour, minute, second, 0, zone).toInstant()

    private fun board(time: Instant) = DepartureBoard.at(terminal, time, rows = 4, zone = zone)

    private fun texts(departures: List<Departure>) = departures.map { it.text }

    @Test
    fun showsTheBusThatLeftThenTheNextOnes() {
        val board = board(date(29, 14, 16))
        assertEquals("14:12", board.departed?.text)
        assertEquals(listOf("14:18", "14:24", "14:30"), texts(board.upcoming))
    }

    @Test
    fun aColumnWithRoomForOneRowShowsTheNextBusNotTheOneThatLeft() {
        // a 2×2 at its smallest with large text fits a single time
        val board = DepartureBoard.at(terminal, date(29, 14, 16), rows = 1, zone = zone)
        assertNull(board.departed)
        assertEquals(listOf("14:18"), texts(board.upcoming))
    }

    @Test
    fun aBusStaysNextThroughItsOwnMinute() {
        val board = board(date(29, 14, 18, 40))
        assertEquals("14:12", board.departed?.text)
        assertEquals("14:18", board.upcoming.first().text)
    }

    @Test
    fun beforeTheFirstBusEveryRowIsUpcoming() {
        val board = board(date(29, 4, 0))
        assertNull(board.departed)
        assertEquals(listOf("05:00", "14:12", "14:18", "14:24"), texts(board.upcoming))
    }

    @Test
    fun afterTheLastBusItShowsTheNextServiceDay() {
        val friday = board(date(30, 23, 0))
        assertEquals("22:46", friday.departed?.text)
        assertEquals(listOf("06:00", "06:30"), texts(friday.upcoming))
    }

    @Test
    fun aDayWithoutServiceStaysEmpty() {
        val sunday = board(date(1, 10, 0, month = 11))
        assertNull(sunday.departed)
        assertEquals(emptyList<Departure>(), sunday.upcoming)
    }

    @Test
    fun changesAMinuteAfterEachDeparture() {
        val changes = DepartureBoard.changes(terminal, date(29, 14, 16), date(29, 14, 31), zone)
        assertEquals(listOf(date(29, 14, 19), date(29, 14, 25), date(29, 14, 31)), changes)
    }

    @Test
    fun changesAtThreeForTheNewServiceDay() {
        val changes = DepartureBoard.changes(terminal, date(29, 22, 0), date(30, 3, 30), zone)
        assertEquals(listOf(date(29, 22, 47), date(30, 3, 0)), changes)
    }

    /** Line 25N: weekday runs either side of midnight, none at the weekend. */
    private val nightLine = WidgetTimetable.Terminal(
        name = "Disp. Zorilor",
        departures = mapOf(ServiceDay.WEEKDAY to listOf("23:00", "23:30", "00:05", "00:35", "01:10").toDepartures()),
    )

    @Test
    fun afterMidnightTheNightRunsAreStillNext() {
        // Friday 00:20 runs Thursday's timetable
        val friday = DepartureBoard.at(nightLine, date(30, 0, 20), rows = 4, zone = zone)
        assertEquals("00:05", friday.departed?.text)
        assertEquals(listOf("00:35", "01:10"), texts(friday.upcoming))
        // Saturday 00:20 still runs Friday's
        assertEquals("00:35", DepartureBoard.at(nightLine, date(31, 0, 20), rows = 4, zone = zone).upcoming.first().text)
        // after the last night run, the next service day starts at 23:00
        val late = DepartureBoard.at(nightLine, date(30, 1, 30), rows = 4, zone = zone)
        assertEquals("01:10", late.departed?.text)
        assertEquals(listOf("23:00", "23:30", "00:05"), texts(late.upcoming))
    }

    @Test
    fun changesAfterEachNightRun() {
        val changes = DepartureBoard.changes(nightLine, date(29, 22, 0), date(30, 2, 0), zone)
        assertEquals(listOf(date(29, 23, 1), date(29, 23, 31), date(30, 0, 6), date(30, 0, 36), date(30, 1, 11)), changes)
    }

    @Test
    fun readsClujTimeOnAPhoneInAnotherZone() {
        val phone = TimeZone.getDefault()
        TimeZone.setDefault(TimeZone.getTimeZone("America/New_York"))
        try {
            val board = DepartureBoard.at(terminal, date(29, 14, 16), rows = 4)
            assertEquals("14:12", board.departed?.text)
            assertEquals(listOf(date(29, 14, 19)), DepartureBoard.changes(terminal, date(29, 14, 16), date(29, 14, 20)))
        } finally {
            TimeZone.setDefault(phone)
        }
    }

    /** The same runs every day, either side of the night the clocks change (03:00 or 04:00). */
    private val night = WidgetTimetable.Terminal(
        name = "Disp. Zorilor",
        departures = ServiceDay.entries.associateWith { listOf("02:30", "03:30", "08:00").toDepartures() },
    )

    /** 2026-03-29: 03:00 jumps to 04:00, so 03:31 never shows and the 03:30 bus leaves the board at 04:00. */
    @Test
    fun changesOnTheSpringForwardNight() {
        val changes = DepartureBoard.changes(night, date(29, 0, 30, month = 3), date(29, 9, 0, month = 3), zone)
        assertEquals(
            listOf(date(29, 2, 31, month = 3), date(29, 4, 0, month = 3), date(29, 8, 1, month = 3)),
            changes,
        )
        assertEquals("08:00", DepartureBoard.at(night, date(29, 8, 0, 30, month = 3), rows = 4, zone = zone).upcoming.first().text)
    }

    /** 2026-10-25: 04:00 falls back to 03:00, the new service day starts at the first 03:00, and the morning keeps to the clock on the wall. */
    @Test
    fun changesOnTheFallBackNight() {
        val changes = DepartureBoard.changes(night, date(25, 0, 30), date(25, 9, 0), zone)
        assertEquals(listOf(date(25, 2, 31), date(25, 3, 0), date(25, 3, 31), date(25, 8, 1)), changes)
        assertEquals("08:00", DepartureBoard.at(night, date(25, 8, 0, 30), rows = 4, zone = zone).upcoming.first().text)
    }
}

class TerminalNameTest {
    @Test
    fun display() {
        listOf(
            "Disp. Zorilor" to "Zorilor",
            "Disp. IRA" to "IRA",
            "P-ta Garii Noi" to "P-ța Garii Noi",
            "P-ta. Agroalimentara IRA" to "P-ța Agroalimentara IRA",
            "M-Primaria Dezmir Pl." to "Primaria Dezmir",
            "M-Scoala Suceagu Pl" to "Scoala Suceagu",
            "EMERSON" to "Emerson",
            "Snagov Nord" to "Snagov Nord",
        ).forEach { (raw, expected) -> assertEquals(raw, expected, TerminalName.display(raw)) }
    }
}

class WidgetTimetableTest {
    private fun timetable(names: List<String>, favorites: List<String> = emptyList()) =
        WidgetTimetable(names.map { WidgetTimetable.Line(it, emptyList()) }, favorites)

    @Test
    fun pickerListsFavoritesFirstThenLinesInNaturalOrder() {
        val timetable = timetable(listOf("9", "35", "24B", "2"), favorites = listOf("35"))
        assertEquals(listOf("35", "2", "9", "24B"), timetable.pickerOrder.map { it.shortName })
    }

    @Test
    fun unpickedSlotsTakeTheNextFavoriteNotAlreadyShown() {
        val timetable = timetable(listOf("9", "35", "24B", "2"), favorites = listOf("35", "9", "2"))
        assertEquals(listOf("9", "35", "2"), timetable.lines(listOf(null, "35", null, null)).map { it.shortName })
    }

    @Test
    fun withoutFavoritesTheDefaultLineFillsTheFirstSlot() {
        val timetable = timetable(listOf("9", "25", "35"))
        assertEquals(listOf("25"), timetable.lines(listOf(null, null)).map { it.shortName })
        assertEquals(listOf("25"), timetable.lines(listOf("25", null)).map { it.shortName })
    }
}
