package com.mihaicrisan.busucluj.data

import com.mihaicrisan.busucluj.data.model.Departure
import com.mihaicrisan.busucluj.data.model.ServiceClock
import com.mihaicrisan.busucluj.data.model.ServiceDay
import com.mihaicrisan.busucluj.data.model.toDepartures
import com.mihaicrisan.busucluj.feature.map.sheet.DayStrip
import com.mihaicrisan.busucluj.feature.map.sheet.DrumRow
import com.mihaicrisan.busucluj.feature.map.sheet.RailRange
import com.mihaicrisan.busucluj.feature.map.sheet.TimetableAnchor
import com.mihaicrisan.busucluj.feature.schedules.DirectionSchedule
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Test

class ServiceClockTest {
    /** Line 25N on weekdays, as the backend sends it. */
    private val night = listOf("23:00", "23:30", "00:05", "00:35", "01:10").toDepartures()

    /** A day line whose last run leaves after midnight. */
    private val lateDay = listOf("00:10", "05:00", "12:00", "23:50").toDepartures()

    private fun at(year: Int, month: Int, day: Int, hour: Int, minute: Int) =
        ServiceClock.at(LocalDateTime.of(year, month, day, hour, minute))

    @Test
    fun nightRunsFollowTheEveningOnes() {
        assertEquals(listOf("23:00", "23:30", "00:05", "00:35", "01:10"), night.map { it.text })
        assertEquals(listOf(1380, 1410, 1445, 1475, 1510), night.map { it.serviceMinutes })
    }

    @Test
    fun aRunAfterMidnightIsTheDayLinesLast() {
        assertEquals(listOf("05:00", "12:00", "23:50", "00:10"), lateDay.map { it.text })
    }

    @Test
    fun afterMidnightTheClockStaysOnTheEveningsServiceDay() {
        // 2026-12-01 is a Tuesday: 00:20 is Monday's weekday timetable, 24:20 into it
        assertEquals(ServiceClock(LocalDate.of(2026, 11, 30), 1460), at(2026, 12, 1, 0, 20))
        assertEquals(ServiceDay.WEEKDAY, at(2026, 12, 1, 0, 20).day)
        // Sunday 00:20 still runs Saturday's, Monday 00:20 Sunday's
        assertEquals(ServiceDay.SATURDAY, at(2026, 11, 29, 0, 20).day)
        assertEquals(ServiceDay.SUNDAY, at(2026, 11, 30, 0, 20).day)
        assertEquals(1460, at(2026, 11, 29, 0, 20).minute)
    }

    @Test
    fun anInstantReadsClujTimeWhateverThePhonesZone() {
        val phone = TimeZone.getDefault()
        TimeZone.setDefault(TimeZone.getTimeZone("America/New_York"))
        try {
            // 22:20Z in winter is 00:20 Wednesday in Cluj: Tuesday's service day, 24:20 into it
            val clock = ServiceClock.at(Instant.parse("2026-12-01T22:20:00Z"))
            assertEquals(ServiceClock(LocalDate.of(2026, 12, 1), 1460), clock)
            assertEquals(ServiceDay.WEEKDAY, clock.day)
        } finally {
            TimeZone.setDefault(phone)
        }
    }

    @Test
    fun theServiceDayTurnsAtThree() {
        assertEquals(ServiceClock(LocalDate.of(2026, 11, 28), 1619), at(2026, 11, 29, 2, 59))
        assertEquals(ServiceClock(LocalDate.of(2026, 11, 29), 180), at(2026, 11, 29, 3, 0))
        assertEquals(ServiceDay.SUNDAY, at(2026, 11, 29, 3, 0).day)
        assertEquals(ServiceClock(LocalDate.of(2026, 11, 29), 1439), at(2026, 11, 29, 23, 59))
    }

    @Test
    fun theNextDepartureCrossesMidnight() {
        fun next(departures: List<Departure>, clock: ServiceClock) =
            TimetableAnchor.nextIndex(departures, clock.minute)?.let { departures[it].text }
        // at 00:20 the 00:35 is next, not the 23:00 of the evening to come
        assertEquals("00:35", next(night, at(2026, 12, 1, 0, 20)))
        assertEquals("00:05", next(night, at(2026, 11, 30, 23, 40)))
        assertEquals("00:10", next(lateDay, at(2026, 12, 1, 0, 5)))
        assertEquals(null, next(night, at(2026, 12, 1, 1, 30)))
        assertEquals("23:00", next(night, at(2026, 12, 1, 3, 0)))

        val direction = DirectionSchedule(0, "Disp. Zorilor", "Gara", night)
        val clock = at(2026, 11, 30, 23, 40)
        assertEquals(25, direction.next(clock.minute)?.let { it.serviceMinutes - clock.minute })
    }

    @Test
    fun theRailsNowChipShowsOnceTheDrumLeavesNow() {
        val day = listOf("05:00", "12:00", "23:50").toDepartures()
        val beforeFirstBus = at(2026, 12, 1, 4, 0).minute
        // resting on the next bus, nothing to go back to
        assertEquals(false, TimetableAnchor.showsNow(isToday = true, departures = day, resting = 0, now = beforeFirstBus))
        // flicked to noon before the first bus: the chip brings it back
        assertEquals(true, TimetableAnchor.showsNow(isToday = true, departures = day, resting = 1, now = beforeFirstBus))
        // after the last run the drum rests on it; flicked to an earlier run, the chip shows
        val afterMidnight = at(2026, 12, 1, 0, 30).minute
        assertEquals(false, TimetableAnchor.showsNow(isToday = true, departures = day, resting = 2, now = afterMidnight))
        assertEquals(true, TimetableAnchor.showsNow(isToday = true, departures = day, resting = 0, now = afterMidnight))
        assertEquals(true, TimetableAnchor.showsNow(isToday = false, departures = day, resting = 0, now = beforeFirstBus))
    }

    @Test
    fun afterItsLastRunTodaysDrumRestsOnItDimmed() {
        // 25N at 01:30 on its service day: every run has left
        val clock = at(2026, 12, 1, 1, 30)
        val resting = TimetableAnchor.restingIndex(night, anchor = null, isToday = true, now = clock.minute, todayNext = null)
        assertEquals("01:10", resting?.let { night[it].text })
        val rows = DayStrip.window(night, resting!!, dimBefore = clock.minute)
        assertEquals(listOf("00:35", "01:10"), rows.filterIsInstance<DrumRow.Time>().map { it.departure.text })
        assertEquals(true, rows.filterIsInstance<DrumRow.Time>().all { it.isPast })
    }

    @Test
    fun theRailRunsPastMidnightOnlyForNightRuns() {
        assertEquals(20 * 60..26 * 60, RailRange.of(night.map { it.serviceMinutes }).minutes)
        assertEquals(listOf(21, 24), RailRange.of(night.map { it.serviceMinutes }).labelHours(3))
        assertEquals(5 * 60..25 * 60, RailRange.of(lateDay.map { it.serviceMinutes }).minutes)
    }
}
