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
    fun daysSplitByDayAndDirection() {
        val days = TimetableDays(line25)
        assertTrue(days.runs(ServiceDay.SUNDAY))
        assertEquals(
            listOf("06:00", "09:52", "22:10"),
            days.departures(ServiceDay.SATURDAY, direction = 1, fallingBack = false).map { it.text },
        )
        assertFalse(TimetableDays(line25.take(1)).runs(ServiceDay.SUNDAY))
    }

    // strip

    private val weekday = DayStrip.window(times("09:39", "09:44", "09:49", "09:54", "09:59"), resting = 1, dimBefore = null)
    private val saturday = DayStrip.window(times("09:40", "09:50", "10:04"), resting = 1, dimBefore = null)
    private val sunday = DayStrip.window(times("09:55"), resting = 0, dimBefore = null)

    private fun DayStrip.Group.slots(offset: Float) = (0 until DayStrip.ROWS).map { slot(it, offset) }

    @Test
    fun windowIsOneRowAboveTheRestingRowAndFourBelow() {
        val window = DayStrip.window(times("09:40", "09:50", "10:04"), resting = 1, dimBefore = minute("09:45"))
        assertEquals(6, window.size)
        assertEquals(DrumRow.Time(Departure(9, 40), isPast = true), window[0])
        assertEquals(DrumRow.Time(Departure(9, 50), isPast = false), window[1])
        assertTrue(window.drop(3).all { it == null })
    }

    @Test
    fun forwardStripPutsTheNewDaySixRowsBelow() {
        val strip = DayStrip().spin(DaySpin.FORWARD, weekday, drift = 0f, next = saturday, drawn = 0f)
        assertEquals(6f, strip.target)
        assertEquals(listOf(0f, 6f), strip.groups.map { it.base })
        val (old, new) = strip.groups
        assertEquals(listOf(0f, 1f, 2f, 3f, 4f, 5f), old.slots(0f))
        assertEquals(listOf(6f, 7f, 8f, 9f, 10f, 11f), new.slots(0f))
        assertEquals(listOf(0f, 1f, 2f, 3f, 4f, 5f), new.slots(6f))
    }

    @Test
    fun backwardStripPutsTheNewDaySixRowsAbove() {
        val strip = DayStrip().spin(DaySpin.BACKWARD, saturday, drift = 0f, next = weekday, drawn = 0f)
        assertEquals(-6f, strip.target)
        assertEquals(listOf(-6f, -5f, -4f, -3f, -2f, -1f), strip.groups[1].slots(0f))
    }

    @Test
    fun oldRowsFadeOutAsNewRowsFadeInWithTheOffset() {
        val (old, new) = DayStrip().spin(DaySpin.FORWARD, weekday, drift = 0f, next = saturday, drawn = 0f).groups
        assertEquals(1f, old.alpha(0f))
        assertEquals(0f, new.alpha(0f))
        assertEquals(0.5f, old.alpha(3f))
        assertEquals(0.5f, new.alpha(3f))
        assertEquals(0f, old.alpha(6f))
        assertEquals(1f, new.alpha(6f))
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
        assertEquals(12f, strip.target)
        assertEquals(listOf(0f, 6f, 12f), strip.groups.map { it.base })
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
        assertEquals(-6f, strip.target)
        assertTrue(strip.groups.any { it.fadeCenter == 0f && it.rows == weekday })
        assertTrue(strip.groups.any { it.fadeCenter == -6f && it.rows == sunday })
    }

    @Test
    fun aFaintDayAheadIsDroppedRatherThanPassedThrough() {
        val strip = DayStrip()
            .spin(DaySpin.FORWARD, weekday, drift = 0f, next = saturday, drawn = 0f)
            .spin(DaySpin.BACKWARD, emptyList(), drift = 0f, next = sunday, drawn = 5.9f)
        assertFalse(strip.groups.any { it.rows == weekday })
        assertEquals(-0.1f, strip.target, 1e-5f)
    }

    @Test
    fun theStripNeverHoldsMoreThanEighteenRows() {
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
        assertEquals(6f, calm.target)
    }

    @Test
    fun settlingClearsTheStripButKeepsTheOffset() {
        val settled = DayStrip().spin(DaySpin.FORWARD, weekday, drift = 0f, next = saturday, drawn = 0f).settle()
        assertFalse(settled.isSpinning)
        val next = settled.spin(DaySpin.FORWARD, saturday, drift = 0f, next = sunday, drawn = 0f)
        assertEquals(listOf(6f, 12f), next.groups.map { it.base })
    }

    // falloff and TalkBack

    @Test
    fun falloffMatchesTheBoard() {
        assertEquals(0.8f, DrumFalloff.at(1f).alpha, 1e-6f)
        assertEquals(0.71f, DrumFalloff.at(1.5f).alpha, 1e-6f)
        assertEquals(0.62f, DrumFalloff.at(-2f).alpha, 1e-6f)
        assertEquals(0.45f, DrumFalloff.at(3f).alpha, 1e-6f)
        assertEquals(0.3f, DrumFalloff.at(4f).alpha, 1e-6f)
        assertEquals(0.3f, DrumFalloff.at(7f).alpha, 1e-6f)
    }

    @Test
    fun rowsRideAWheelSevenRowsInRadius() {
        val front = DrumFalloff.at(0f)
        assertEquals(1f, front.scale, 1e-6f)
        assertEquals(0f, front.rotationX, 1e-6f)
        assertEquals(0f, front.shift, 1e-6f)
        // a row away turns about 8 degrees and closes up a hair
        assertEquals(-8.185f, DrumFalloff.at(1f).rotationX, 1e-3f)
        assertTrue(DrumFalloff.at(1f).shift < 0f)
        assertEquals(-DrumFalloff.at(3f).shift, DrumFalloff.at(-3f).shift, 1e-6f)
        assertTrue(DrumFalloff.at(4f).scale < DrumFalloff.at(2f).scale)
        assertEquals(-90f, DrumFalloff.at(20f).rotationX, 1e-4f)
        // rows close up but never cross, past the wheel's edge included
        val drawn = (-24..40).map { it / 2f }.map { it + DrumFalloff.at(it).shift }
        assertTrue(drawn.zipWithNext().all { (a, b) -> a < b })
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
