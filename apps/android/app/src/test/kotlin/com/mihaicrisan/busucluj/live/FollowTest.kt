package com.mihaicrisan.busucluj.live

import com.mihaicrisan.busucluj.station.StationTimes
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** When a followed bus counts as arrived; the same rules as the iOS Live Activity. */
class FollowTest {
    private val start = Instant.parse("2026-11-03T20:50:00Z")

    private fun at(seconds: Long): Instant = start.plusSeconds(seconds)

    private fun bus(arrivesAt: Instant, stopsAway: Int = 2) =
        StationTimes.Live("35", 3, "v35", arrivesAt.toEpochMilli(), start.toEpochMilli(), stopsAway)

    @Test
    fun aBusOnItsWayIsNotArrived() {
        val follow = Follow().next(listOf(bus(at(300))), "v35", at(0))
        assertFalse(follow.hasArrived(at(10)))
        assertNull(follow.missingSince)
    }

    @Test
    fun goneAfterReachingTheStationIsArrived() {
        val atStation = Follow().next(listOf(bus(at(300), stopsAway = 0)), "v35", at(0))
        assertTrue(atStation.wasAtStation)
        assertFalse(atStation.hasArrived(at(5)))
        assertTrue(atStation.next(emptyList(), "v35", at(20)).hasArrived(at(20)))
    }

    @Test
    fun goneAfterItsTimeIsArrived() {
        val follow = Follow().next(listOf(bus(at(60))), "v35", at(0)).next(emptyList(), "v35", at(70))
        assertTrue(follow.hasArrived(at(70)))
    }

    @Test
    fun aBriefGapBeforeItsTimeIsASyncHiccup() {
        val missing = Follow().next(listOf(bus(at(600))), "v35", at(0)).next(emptyList(), "v35", at(30))
        assertFalse(missing.hasArrived(at(60)))
        assertTrue(missing.hasArrived(at(90)))
        val back = missing.next(listOf(bus(at(600))), "v35", at(60))
        assertNull(back.missingSince)
        assertFalse(back.hasArrived(at(200)))
    }

    @Test
    fun otherBusesDontCount() {
        val follow = Follow().next(listOf(bus(at(300))), "v35", at(0))
        val other = StationTimes.Live("35", 3, "v99", at(120).toEpochMilli(), start.toEpochMilli())
        assertTrue(follow.next(listOf(other), "v35", at(10)).missingSince != null)
    }

    @Test
    fun atTheStationReadsNowOnlyWhileTheDataIsFresh() {
        val atStation = Follow().next(listOf(bus(at(0), stopsAway = 0)), "v35", at(0))
        assertEquals(Follow.Reading.AtStation, atStation.reading(at(20)))
        // the socket dropped: no new list, and the last one is too old to say it's there now
        assertEquals(Follow.Reading.Lost, atStation.reading(at(150)))
        assertFalse(atStation.hasArrived(at(150)))
    }

    @Test
    fun aFreshBusOnItsWayReadsItsMinutesThenItsEstimate() {
        val follow = Follow().next(listOf(bus(at(360))), "v35", at(0))
        assertEquals(Follow.Reading.Due(StationTimes.Time.Minutes(6, at(360))), follow.reading(at(0)))
        assertEquals(Follow.Reading.Due(StationTimes.Time.Estimated(at(360))), follow.reading(at(150)))
        assertEquals(Follow.Reading.Waiting, Follow().reading(at(0)))
    }

    @Test
    fun aMissingBusChangesAtItsGraceOrItsTime() {
        val missing = Follow().next(listOf(bus(at(600))), "v35", at(0)).next(emptyList(), "v35", at(30))
        assertEquals(at(90), missing.nextChange(at(31)))
    }
}
