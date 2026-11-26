package com.mihaicrisan.busucluj.station

import com.mihaicrisan.busucluj.data.model.StationLine
import com.mihaicrisan.busucluj.station.StationTimes.Time
import java.time.Instant
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

/** A list's stations start and stop only as they come and go; the same rules as iOS `LiveStationsFeed`. */
@OptIn(ExperimentalCoroutinesApi::class)
class LiveStationsFeedTest {
    /** Every station's lines, as the backend would push them; null while loading. */
    private val backend = mutableMapOf<Int, MutableStateFlow<List<StationLine>?>>()
    private val started = mutableListOf<Int>()
    private val stopped = mutableListOf<Int>()

    private fun source(stopId: Int): Flow<List<StationLine>?> = flow {
        started += stopId
        try {
            backend.getOrPut(stopId) { MutableStateFlow(null) }.collect { emit(it) }
        } finally {
            stopped += stopId
        }
    }

    private fun TestScope.feed() = LiveStationsFeed(backgroundScope, ::source)

    private fun lines(line: String) = listOf(
        StationLine(
            tripId = "${line}_0",
            routeId = line.hashCode(),
            routeShortName = line,
            routeType = 3,
            headsign = "Bucium",
            arrival = null,
            time = Time.Scheduled(Instant.EPOCH, exact = true),
            later = emptyList(),
            minutesAway = 5,
        ),
    )

    @Test
    fun aNewListStartsOnlyTheNewStations() = runTest {
        val feed = feed()
        feed.follow(listOf(1, 2))
        runCurrent()
        feed.follow(listOf(1, 2, 3))
        runCurrent()

        assertEquals(listOf(1, 2, 3), started)
        assertEquals(emptyList<Int>(), stopped)
    }

    @Test
    fun aStationGoneFromTheListStopsKeepingItsBusesAndLoadsAfreshWhenItReturns() = runTest {
        val feed = feed()
        feed.follow(listOf(1, 2))
        runCurrent()
        backend.getValue(2).value = lines("25")
        runCurrent()

        feed.follow(listOf(1))
        runCurrent()
        assertEquals(listOf(2), stopped)
        // its row is fading out of the list: it keeps what it showed
        assertEquals(lines("25"), feed.flow(2).value)

        backend.getValue(2).value = null
        feed.follow(listOf(1, 2))
        assertNull(feed.flow(2).value)
        runCurrent()
        assertEquals(listOf(1, 2, 2), started)
    }

    @Test
    fun aRowGetsTheSameFlowOnEveryAsk() = runTest {
        val feed = feed()
        assertSame(feed.flow(1), feed.flow(1))
        feed.follow(listOf(1))
        feed.follow(listOf(2))
        feed.follow(listOf(1))
        assertSame(feed.flow(1), feed.flow(1))
    }

    @Test
    fun comingBackOnScreenRestartsEveryStation() = runTest {
        val feed = feed()
        feed.follow(listOf(1, 2))
        runCurrent()
        feed.stop()
        runCurrent()
        assertEquals(listOf(1, 2), stopped.sorted())

        feed.follow(listOf(1, 2))
        runCurrent()
        assertEquals(listOf(1, 1, 2, 2), started.sorted())
    }

    @Test
    fun anIdRemovedWithinTheDelayNeverSubscribes() = runTest {
        val feed = feed()
        feed.follow(listOf(1), delay = 250.milliseconds)
        advanceTimeBy(100)
        feed.follow(listOf(2), delay = 250.milliseconds)
        advanceTimeBy(300)

        assertEquals(listOf(2), started)
    }

    @Test
    fun anIdKeptAcrossTypingWaitsOnlyItsFirstDelay() = runTest {
        val feed = feed()
        feed.follow(listOf(1), delay = 250.milliseconds)
        advanceTimeBy(200)
        feed.follow(listOf(1, 2), delay = 250.milliseconds)
        advanceTimeBy(100)

        assertEquals(listOf(1), started)
    }

    @Test
    fun stopKeepsTheLastDataUntilFreshBusesLand() = runTest {
        val feed = feed()
        feed.follow(listOf(1))
        runCurrent()
        backend.getValue(1).value = lines("25")
        runCurrent()

        feed.stop()
        runCurrent()
        assertEquals(listOf(1), stopped)
        assertEquals(lines("25"), feed.flow(1).value)

        // back on screen: the subscription starts loading again, the old buses stay meanwhile
        backend.getValue(1).value = null
        feed.follow(listOf(1))
        runCurrent()
        assertEquals(lines("25"), feed.flow(1).value)

        backend.getValue(1).value = lines("24B")
        runCurrent()
        assertEquals(lines("24B"), feed.flow(1).value)
    }

    @Test
    fun aRowAskingBeforeTheListIsFollowedGetsItsLinesOnceTheyLand() = runTest {
        val feed = feed()
        val row = feed.flow(1)
        feed.follow(listOf(1))
        runCurrent()
        backend.getValue(1).value = lines("25")
        runCurrent()

        assertEquals(lines("25"), row.value)
    }
}
