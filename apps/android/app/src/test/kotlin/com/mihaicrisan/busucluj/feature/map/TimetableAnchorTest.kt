package com.mihaicrisan.busucluj.feature.map

import com.mihaicrisan.busucluj.data.convex.dto.PlainSchedule
import com.mihaicrisan.busucluj.data.model.Departure
import com.mihaicrisan.busucluj.data.model.ServiceDay
import com.mihaicrisan.busucluj.data.model.parseDeparture
import com.mihaicrisan.busucluj.data.model.toDepartures
import com.mihaicrisan.busucluj.feature.map.sheet.DaySpin
import com.mihaicrisan.busucluj.feature.map.sheet.DayStrip
import com.mihaicrisan.busucluj.feature.map.sheet.DrumFalloff
import com.mihaicrisan.busucluj.feature.map.sheet.DrumRow
import com.mihaicrisan.busucluj.feature.map.sheet.RailRange
import com.mihaicrisan.busucluj.feature.map.sheet.TimetableAnchor
import com.mihaicrisan.busucluj.feature.map.sheet.TimetableDays
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class TimetableAnchorTest {
    private fun times(vararg raw: String): List<Departure> = raw.toList().toDepartures()

    private fun minute(raw: String): Int = parseDeparture(raw)!!.serviceMinutes

    // landing

    @Test
    fun landsOnTheFirstDepartureAtOrAfterTheAnchor() {
        val day = times("09:40", "09:50", "10:04")
        assertEquals(1, TimetableAnchor.landingIndex(day, minute("09:44")))
        assertEquals(1, TimetableAnchor.landingIndex(day, minute("09:50")))
        assertEquals(0, TimetableAnchor.landingIndex(day, 0))
    }

    @Test
    fun landsOnTheLastDepartureWhenTheAnchorIsPastTheEnd() {
        assertEquals(1, TimetableAnchor.landingIndex(times("05:10", "22:40"), minute("23:30")))
    }

    @Test
    fun noLandingOnAnEmptyDay() {
        assertNull(TimetableAnchor.landingIndex(emptyList(), 600))
    }

    @Test
    fun todaysNextIsNullOnceTheLastBusLeft() {
        val day = times("05:10", "22:40")
        assertEquals(1, TimetableAnchor.nextIndex(day, minute("22:40")))
        assertNull(TimetableAnchor.nextIndex(day, minute("22:41")))
    }

    @Test
    fun aDrumFollowingNowRestsOnTodaysNextOrLandsWhereItWouldOnAnotherDay() {
        val today = times("09:39", "09:44", "09:49")
        val saturday = times("09:40", "09:50", "10:04")
        fun following(departures: List<Departure>, isToday: Boolean, now: Int, todayNext: Int?) =
            TimetableAnchor.restingIndex(departures, anchor = null, isToday = isToday, now = now, todayNext = todayNext)
        val now = minute("09:41")
        assertEquals(1, following(today, isToday = true, now = now, todayNext = minute("09:44")))
        // another day keeps today's next departure, 09:44 → 09:50
        assertEquals(1, following(saturday, isToday = false, now = now, todayNext = minute("09:44")))
        // today is done: the last departure (drawn as past) today, now elsewhere
        assertEquals(2, following(today, isToday = true, now = minute("23:00"), todayNext = null))
        // a direction without departures that day keeps the dash
        assertNull(following(emptyList(), isToday = true, now = minute("23:00"), todayNext = null))
        assertEquals(2, following(saturday, isToday = false, now = minute("23:00"), todayNext = null))
    }

    @Test
    fun anAnchoredDrumLandsOnItsAnchorEvenToday() {
        val today = times("09:39", "09:44", "18:15")
        val resting = TimetableAnchor.restingIndex(
            today, anchor = minute("18:00"), isToday = true, now = minute("09:41"), todayNext = minute("09:44"),
        )
        assertEquals(2, resting)
    }

    // day order and spin

    @Test
    fun daysOrderMonFriSaturdaySunday() {
        assertEquals(listOf(ServiceDay.WEEKDAY, ServiceDay.SATURDAY, ServiceDay.SUNDAY), ServiceDay.entries.sorted())
    }

    @Test
    fun laterDaysSpinForwardEarlierBackwardWithoutWrapping() {
        assertEquals(DaySpin.FORWARD, DaySpin.of(ServiceDay.WEEKDAY, ServiceDay.SATURDAY))
        assertEquals(DaySpin.FORWARD, DaySpin.of(ServiceDay.SATURDAY, ServiceDay.SUNDAY))
        assertEquals(DaySpin.BACKWARD, DaySpin.of(ServiceDay.SUNDAY, ServiceDay.WEEKDAY))
        assertEquals(DaySpin.BACKWARD, DaySpin.of(ServiceDay.SATURDAY, ServiceDay.WEEKDAY))
        assertNull(DaySpin.of(ServiceDay.SUNDAY, ServiceDay.SUNDAY))
    }

    // rail

    /** Line 25 on dev: first bus 05:xx, last 22:xx, Mon–Fri busiest. */
    private val line25 = listOf(
        row("lv", listOf("05:20", "09:44", "22:30"), listOf("05:35", "09:46", "22:45")),
        row("s", listOf("05:50", "09:50"), listOf("06:00", "09:52", "22:10")),
        row("d", listOf("06:20"), listOf("06:30", "21:55")),
    )

    private fun row(day: String, inbound: List<String>, outbound: List<String>) = PlainSchedule(
        id = day, routeShortName = "25", serviceDay = day, routeLongName = "", serviceName = "", serviceStart = "",
        inStopName = "Disp. Clăbucet", outStopName = "Snagov Nord", inDepartures = inbound, outDepartures = outbound,
    )

    @Test
    fun railSpansEveryDayAndBothDirections() {
        val days = TimetableDays(line25)
        assertEquals(RailRange.spanning(5, 23), days.rail)
        assertTrue(days.runs(ServiceDay.SUNDAY))
        assertEquals(
            listOf("06:00", "09:52", "22:10"),
            days.departures(ServiceDay.SATURDAY, direction = 1, fallingBack = false).map { it.text },
        )
        assertFalse(TimetableDays(line25.take(1)).runs(ServiceDay.SUNDAY))
    }

    @Test
    fun railSpansAtLeastSixHours() {
        assertEquals(RailRange.spanning(7, 13), RailRange.of(listOf(minute("07:10"), minute("09:20"))))
        assertEquals(RailRange.spanning(18, 24), RailRange.of(listOf(minute("22:10"), minute("23:20"))))
    }

    @Test
    fun minuteAndXRoundTrip() {
        val rail = RailRange.spanning(5, 23)
        val width = 379f * 2.625f
        assertEquals(0f, rail.x(5 * 60, width), 0f)
        assertEquals(width, rail.x(23 * 60, width), 0.01f)
        for (minute in 5 * 60..23 * 60 step 7) {
            assertEquals(minute, rail.minute(rail.x(minute, width), width))
        }
        assertEquals(5 * 60, rail.minute(-40f, width))
        assertEquals(23 * 60, rail.minute(width + 900f, width))
    }

    @Test
    fun labelsEveryThreeHoursInsideTheEnds() {
        val rail = RailRange.spanning(5, 23)
        assertEquals(listOf(6, 9, 12, 15, 18, 21), rail.labelHours(3))
        assertEquals(listOf(6, 12, 18), rail.labelHours(6))
    }

    @Test
    fun oneHapticPerHourCrossed() {
        assertEquals(1, TimetableAnchor.hourCrossings(minute("09:59"), minute("10:00")))
        assertEquals(0, TimetableAnchor.hourCrossings(minute("10:00"), minute("10:59")))
        assertEquals(13, TimetableAnchor.hourCrossings(minute("18:10"), minute("05:00")))
    }

    @Test
    fun talkBackStepsByWholeHours() {
        assertEquals(minute("19:00"), TimetableAnchor.wholeHour(minute("18:15"), 1))
        assertEquals(minute("18:00"), TimetableAnchor.wholeHour(minute("18:15"), -1))
        assertEquals(minute("17:00"), TimetableAnchor.wholeHour(minute("18:00"), -1))
    }

    // strip

    private val weekday = DayStrip.window(times("09:39", "09:44", "09:49", "09:54", "09:59"), resting = 1, dimBefore = null)
    private val saturday = DayStrip.window(times("09:40", "09:50", "10:04"), resting = 1, dimBefore = null)
    private val sunday = DayStrip.window(times("09:55"), resting = 0, dimBefore = null)

    private fun DayStrip.Group.slots(offset: Float) = (0 until DayStrip.ROWS).map { slot(it, offset) }

    @Test
    fun windowIsOneRowAboveTheRestingRowAndThreeBelow() {
        val window = DayStrip.window(times("09:40", "09:50", "10:04"), resting = 1, dimBefore = minute("09:45"))
        assertEquals(5, window.size)
        assertEquals(DrumRow.Time(Departure(9, 40), isPast = true), window[0])
        assertEquals(DrumRow.Time(Departure(9, 50), isPast = false), window[1])
        assertNull(window[3])
        assertNull(window[4])
    }

    @Test
    fun forwardStripPutsTheNewDayFiveRowsBelow() {
        val strip = DayStrip().spin(DaySpin.FORWARD, weekday, drift = 0f, next = saturday, drawn = 0f)
        assertEquals(5f, strip.target)
        assertEquals(listOf(0f, 5f), strip.groups.map { it.base })
        val (old, new) = strip.groups
        assertEquals(listOf(0f, 1f, 2f, 3f, 4f), old.slots(0f))
        assertEquals(listOf(5f, 6f, 7f, 8f, 9f), new.slots(0f))
        assertEquals(listOf(0f, 1f, 2f, 3f, 4f), new.slots(5f))
    }

    @Test
    fun backwardStripPutsTheNewDayFiveRowsAbove() {
        val strip = DayStrip().spin(DaySpin.BACKWARD, saturday, drift = 0f, next = weekday, drawn = 0f)
        assertEquals(-5f, strip.target)
        assertEquals(listOf(-5f, -4f, -3f, -2f, -1f), strip.groups[1].slots(0f))
    }

    @Test
    fun oldRowsFadeOutAsNewRowsFadeInWithTheOffset() {
        val (old, new) = DayStrip().spin(DaySpin.FORWARD, weekday, drift = 0f, next = saturday, drawn = 0f).groups
        assertEquals(1f, old.alpha(0f))
        assertEquals(0f, new.alpha(0f))
        assertEquals(0.5f, old.alpha(2.5f))
        assertEquals(0.5f, new.alpha(2.5f))
        assertEquals(0f, old.alpha(5f))
        assertEquals(1f, new.alpha(5f))
    }

    @Test
    fun aFlingLeftMidRowStartsTheStripWhereTheRowsWere() {
        val strip = DayStrip().spin(DaySpin.FORWARD, weekday, drift = 0.3f, next = saturday, drawn = 0f)
        assertEquals(0.7f, strip.groups[0].slot(1, 0f), 1e-6f)
        assertEquals(1f, strip.groups[0].alpha(0f))
    }

    @Test
    fun rapidTapsRetargetPastTheCurrentTarget() {
        val strip = DayStrip()
            .spin(DaySpin.FORWARD, weekday, drift = 0f, next = saturday, drawn = 0f)
            .spin(DaySpin.FORWARD, emptyList(), drift = 0f, next = sunday, drawn = 2f)
        assertEquals(10f, strip.target)
        assertEquals(listOf(0f, 5f, 10f), strip.groups.map { it.base })
        assertEquals(sunday, strip.groups.last().rows)
    }

    @Test
    fun goingBackToTheSameDayReusesItsRows() {
        val strip = DayStrip()
            .spin(DaySpin.FORWARD, weekday, drift = 0f, next = saturday, drawn = 0f)
            .spin(DaySpin.BACKWARD, emptyList(), drift = 0f, next = weekday, drawn = 2f)
        assertEquals(0f, strip.target)
        assertEquals(2, strip.groups.size)
    }

    @Test
    fun reversingJustAfterLandingPassesTheVisibleDayInsteadOfSwappingIt() {
        val strip = DayStrip()
            .spin(DaySpin.FORWARD, weekday, drift = 0f, next = saturday, drawn = 0f)
            .spin(DaySpin.BACKWARD, emptyList(), drift = 0f, next = sunday, drawn = 0.3f)
        assertEquals(-5f, strip.target)
        assertTrue(strip.groups.any { it.fadeCenter == 0f && it.rows == weekday })
        assertTrue(strip.groups.any { it.fadeCenter == -5f && it.rows == sunday })
    }

    @Test
    fun aFaintDayAheadIsDroppedRatherThanPassedThrough() {
        val strip = DayStrip()
            .spin(DaySpin.FORWARD, weekday, drift = 0f, next = saturday, drawn = 0f)
            .spin(DaySpin.BACKWARD, emptyList(), drift = 0f, next = sunday, drawn = 4.9f)
        assertFalse(strip.groups.any { it.rows == weekday })
        assertEquals(-0.1f, strip.target, 1e-5f)
    }

    @Test
    fun theStripNeverHoldsMoreThanFifteenRows() {
        var strip = DayStrip()
            .spin(DaySpin.FORWARD, weekday, drift = 0f, next = saturday, drawn = 0f)
            .spin(DaySpin.FORWARD, emptyList(), drift = 0f, next = sunday, drawn = 1f)
            .spin(DaySpin.BACKWARD, emptyList(), drift = 0f, next = saturday, drawn = 2f)
        assertEquals(DayStrip.MAX_GROUPS, strip.groups.size)
        strip = strip.spin(DaySpin.FORWARD, emptyList(), drift = 0f, next = sunday, drawn = 0f)
        assertTrue(strip.groups.size <= DayStrip.MAX_GROUPS)
        val target = strip.target
        assertTrue(strip.groups.any { it.fadeCenter == target && it.rows == sunday })
    }

    @Test
    fun aDashOrACrossfadeStaysInPlace() {
        val dash = DayStrip().spin(DaySpin.FORWARD, weekday, drift = 0f, next = DayStrip.dash, drawn = 0f)
        assertEquals(1f, dash.groups[1].slot(1, 0f))
        val calm = DayStrip().spin(null, weekday, drift = 0f, next = saturday, drawn = 0f)
        assertTrue(calm.groups.none { it.moves })
        assertEquals(5f, calm.target)
    }

    @Test
    fun settlingClearsTheStripButKeepsTheOffset() {
        val settled = DayStrip().spin(DaySpin.FORWARD, weekday, drift = 0f, next = saturday, drawn = 0f).settle()
        assertFalse(settled.isSpinning)
        val next = settled.spin(DaySpin.FORWARD, saturday, drift = 0f, next = sunday, drawn = 0f)
        assertEquals(listOf(5f, 10f), next.groups.map { it.base })
    }

    // falloff and TalkBack

    @Test
    fun falloffMatchesTheBoard() {
        assertEquals(1f, DrumFalloff.at(0f).scale)
        assertEquals(0.92f, DrumFalloff.at(-1f).scale, 1e-6f)
        assertEquals(0.84f, DrumFalloff.at(2f).scale, 1e-6f)
        assertEquals(0.76f, DrumFalloff.at(3f).scale, 1e-6f)
        assertEquals(0.7f, DrumFalloff.at(1f).alpha, 1e-6f)
        assertEquals(0.45f, DrumFalloff.at(-2f).alpha, 1e-6f)
        assertEquals(0.22f, DrumFalloff.at(3f).alpha, 1e-6f)
        assertEquals(0.22f, DrumFalloff.at(7f).alpha, 1e-6f)
        assertEquals(-18f, DrumFalloff.at(1f).rotationX)
    }

    /** A string as the app ships it, read from the module's resources (unit tests run in the module directory). */
    private fun string(values: String, file: String, name: String): String {
        val xml = File("src/main/res/$values/$file.xml").readText()
        return Regex("""<string name="$name">(.*?)</string>""").find(xml)?.groupValues?.get(1)
            ?: error("$name missing from $values/$file.xml")
    }

    private fun spoken(values: String, departure: Departure?, left: Boolean = false) = TimetableAnchor.spokenValue(
        template = string(values, "strings_timetable", "timetable_wheel_value"),
        dayLabel = string(values, "strings_sheets", "sheet_day_saturday"),
        departure = departure,
        none = string(values, "strings_timetable", "timetable_no_more_departures"),
        left = left,
    )

    @Test
    fun talkBackReadsTheDayAndTime() {
        assertEquals("Sat, 09:50", spoken("values", Departure(9, 50)))
        assertEquals("Sâmbătă, 09:50", spoken("values-ro", Departure(9, 50)))
        assertEquals("No more departures", spoken("values", null))
        assertEquals("Nu mai sunt plecări", spoken("values-ro", null))
        // resting on the day's last departure after it left
        assertEquals("Sat, 01:10, No more departures", spoken("values", Departure(1, 10), left = true))
        assertEquals("Sâmbătă, 01:10, Nu mai sunt plecări", spoken("values-ro", Departure(1, 10), left = true))
    }
}
