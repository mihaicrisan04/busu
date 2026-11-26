package com.mihaicrisan.busucluj.live

import com.mihaicrisan.busucluj.station.StationTimes
import com.mihaicrisan.busucluj.station.StationTimes.Time
import java.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The ongoing notification's frames, and one watch replacing another while it ends. */
class LiveFramesTest {
    private val base = Instant.parse("2026-11-03T20:50:00Z")
    private val station = LiveWatch.Station(1, "Unirii")
    private val bus = LiveWatch.Bus(1, "Unirii", "v35", "35", 3, "Gara")

    private fun TestScope.now(): Instant = base.plusMillis(testScheduler.currentTime)

    private fun live(arrivesInSeconds: Long, observedAt: Instant, stopsAway: Int = 2) =
        StationTimes.Live("35", 3, "v35", observedAt.plusSeconds(arrivesInSeconds).toEpochMilli(), observedAt.toEpochMilli(), stopsAway)

    private fun TestScope.frames(
        watch: LiveWatch,
        arrivals: MutableStateFlow<Arrivals>,
        startedAt: Instant = now(),
    ) = liveFrames(watch, startedAt, arrivals, flowOf(null)) { now() }

    @Test
    fun aStationRedrawsWhenAMinuteTicksOverAndEndsAfterThirtyMinutes() = runTest {
        val arrivals = MutableStateFlow(Arrivals(listOf(live(360, base)), base))
        val seen = mutableListOf<LiveFrame>()
        val done = backgroundScope.launch { frames(station, arrivals).collect { seen += it } }
        runCurrent()
        assertEquals(Time.Minutes(6, base.plusSeconds(360)), (seen.last() as LiveFrame.Station).rows.single().time)
        advanceTimeBy(31_000)
        assertEquals(5, ((seen.last() as LiveFrame.Station).rows.single().time as Time.Minutes).minutes)
        advanceTimeBy(30 * 60_000L)
        assertEquals(LiveFrame.Ended(arrived = false), seen.last())
        assertTrue(done.isCompleted)
    }

    @Test
    fun aFollowedBusEndsOnceItLeavesTheStation() = runTest {
        val arrivals = MutableStateFlow(Arrivals(listOf(live(0, base, stopsAway = 0)), base))
        val seen = mutableListOf<LiveFrame>()
        backgroundScope.launch { frames(bus, arrivals).collect { seen += it } }
        runCurrent()
        assertEquals(Follow.Reading.AtStation, (seen.last() as LiveFrame.Bus).reading)
        advanceTimeBy(5_000)
        arrivals.value = Arrivals(emptyList(), now())
        runCurrent()
        assertEquals(LiveFrame.Ended(arrived = true), seen.last())
    }

    @Test
    fun aFollowedBusWhoseDataStopsComingInStopsSayingItIsThere() = runTest {
        val arrivals = MutableStateFlow(Arrivals(listOf(live(0, base, stopsAway = 0)), base))
        val seen = mutableListOf<LiveFrame>()
        backgroundScope.launch { frames(bus, arrivals).collect { seen += it } }
        advanceTimeBy(3 * 60_000L)
        assertEquals(Follow.Reading.Lost, (seen.last() as LiveFrame.Bus).reading)
    }

    private class Runs(scope: CoroutineScope, frames: (LiveWatch) -> Flow<LiveFrame>) {
        val shown = mutableListOf<Pair<LiveWatch, LiveFrame>>()
        val finished = mutableListOf<Int>()
        val runner = LiveWatchRunner(scope, frames, show = { watch, frame -> shown += watch to frame }, finish = { finished += it })
    }

    @Test
    fun aReplacementStartedAsTheOldWatchRunsOutIsNeitherDrawnOverNorStopped() = runTest {
        val arrivals = MutableStateFlow(Arrivals(emptyList(), base))
        // the old watch started 29:50 ago, so its time is up 10 seconds from now
        val oldStart = base.minus(LiveWatch.MAX_DURATION).plusSeconds(10)
        val runs = Runs(backgroundScope) { watch -> frames(watch, arrivals, if (watch == bus) oldStart else now()) }
        runs.runner.start(bus, startId = 1)
        advanceTimeBy(10_000)
        // the replacement lands in the same instant the old watch's last frame is due
        runs.runner.start(station, startId = 2)
        runCurrent()
        advanceTimeBy(60_000)
        assertEquals(emptyList<Int>(), runs.finished)
        assertTrue(runs.shown.none { it.second is LiveFrame.Ended })
        assertEquals(station, runs.shown.last().first)
    }

    @Test
    fun aReplacementStartedAsTheFollowedBusArrivesIsNeitherDrawnOverNorStopped() = runTest {
        val busArrivals = MutableStateFlow(Arrivals(listOf(live(0, base, stopsAway = 0)), base))
        val stationArrivals = MutableStateFlow(Arrivals(emptyList(), base))
        val runs = Runs(backgroundScope) { watch -> frames(watch, if (watch == bus) busArrivals else stationArrivals) }
        runs.runner.start(bus, startId = 1)
        advanceTimeBy(5_000)
        busArrivals.value = Arrivals(emptyList(), now())
        runs.runner.start(station, startId = 2)
        runCurrent()
        assertEquals(emptyList<Int>(), runs.finished)
        assertTrue(runs.shown.none { it.second is LiveFrame.Ended })
        assertEquals(station, runs.shown.last().first)
    }

    @Test
    fun aWatchThatEndsBeforeItsReplacementFinishesOnlyItsOwnStart() = runTest {
        val arrivals = MutableStateFlow(Arrivals(listOf(live(0, base, stopsAway = 0)), base))
        val runs = Runs(backgroundScope) { watch -> frames(watch, arrivals) }
        runs.runner.start(bus, startId = 1)
        runCurrent()
        arrivals.value = Arrivals(emptyList(), now())
        runCurrent()
        runs.runner.start(station, startId = 2)
        runCurrent()
        assertEquals(listOf(1), runs.finished)
        assertEquals(bus to LiveFrame.Ended(arrived = true), runs.shown.first { it.second is LiveFrame.Ended })
        assertEquals(station, runs.shown.last().first)
    }

    @Test
    fun aWatchEndsLockedOnceBusuPlusGoes() = runTest {
        val arrivals = MutableStateFlow(Arrivals(listOf(live(360, base)), base))
        val entitled = MutableStateFlow(true)
        val seen = mutableListOf<LiveFrame>()
        val done = backgroundScope.launch { frames(station, arrivals).whileEntitled(entitled).collect { seen += it } }
        runCurrent()
        assertTrue(seen.last() is LiveFrame.Station)
        advanceTimeBy(10 * 60_000L)
        entitled.value = false
        runCurrent()
        assertEquals(LiveFrame.Locked, seen.last())
        assertTrue(done.isCompleted)
    }

    @Test
    fun aWatchStartedWithoutBusuPlusEndsLockedRightAway() = runTest {
        val arrivals = MutableStateFlow(Arrivals(listOf(live(360, base)), base))
        val seen = mutableListOf<LiveFrame>()
        backgroundScope.launch { frames(station, arrivals).whileEntitled(flowOf(false)).collect { seen += it } }
        runCurrent()
        assertEquals(LiveFrame.Locked, seen.last())
    }
}
