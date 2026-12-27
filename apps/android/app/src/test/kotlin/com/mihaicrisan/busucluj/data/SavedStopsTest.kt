package com.mihaicrisan.busucluj.data

import com.mihaicrisan.busucluj.data.convex.dto.PlainStop
import com.mihaicrisan.busucluj.data.local.CacheTtl
import com.mihaicrisan.busucluj.data.local.toDto
import com.mihaicrisan.busucluj.feature.map.MapViewModel
import com.mihaicrisan.busucluj.feature.search.StationSearchViewModel
import com.mihaicrisan.busucluj.telemetry.AnalyticsEvent
import dev.convex.android.ClientException
import dev.convex.android.QuerySubscriber
import dev.convex.android.WebSocketState
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** The last good stops, kept on the phone: shown at launch, refreshed behind. */
@OptIn(ExperimentalCoroutinesApi::class)
class SavedStopsTest {
    private val stops = "actions:getAllStops"

    /** View models run on the main dispatcher. */
    @Before
    fun setMain() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun resetMain() = Dispatchers.resetMain()

    private fun TestScope.backend(vararg saved: Int) = FakeBackend(backgroundScope).apply {
        stopDao.rows = saved.mapIndexed { index, id -> localStop(id, index) }
    }

    private val FakeBackend.shown get() = repository.allStops.value.map { it.stopId }
    private suspend fun FakeBackend.saved() = stopDao.all().map { it.stopId }

    @Test
    fun `saved stops show at once and their refresh lets the first buses go ahead`() = runTest {
        val backend = backend(1, 2)
        lateinit var feed: QuerySubscriber
        backend.ffi.onSubscribe = { _, _, subscriber -> feed = subscriber }
        backend.repository.start()
        runCurrent()
        assertEquals(listOf(1, 2), backend.shown)
        assertEquals(0, backend.ffi.calls(stops))
        feed.onUpdate("[]")
        runCurrent()
        assertEquals(1, backend.ffi.calls(stops))
    }

    @Test
    fun `without a bus feed the refresh still runs, and with nothing saved it never waits`() = runTest {
        val saved = backend(1)
        saved.repository.start()
        advanceTimeBy(5_001)
        assertEquals(1, saved.ffi.calls(stops))

        val fresh = backend()
        fresh.repository.start()
        runCurrent()
        assertEquals(1, fresh.ffi.calls(stops))
    }

    @Test
    fun `saved stops stay when the refresh fails, and it runs again on reconnect`() = runTest {
        val backend = backend(1)
        backend.ffi.action(stops) { throw ClientException.ServerException("down") }
        backend.repository.start()
        advanceTimeBy(5_001)
        assertEquals(listOf(1), backend.shown)
        assertEquals(listOf(1), backend.saved())

        backend.ffi.action(stops) { "[${stopJson(1)},${stopJson(2)}]" }
        backend.ffi.pushSocket(WebSocketState.CONNECTING)
        backend.ffi.pushSocket(WebSocketState.CONNECTED)
        advanceTimeBy(11_000)
        assertEquals(listOf(1, 2), backend.shown)
        assertEquals(listOf(1, 2), backend.saved())
    }

    @Test
    fun `an empty answer never replaces the saved stops`() = runTest {
        val backend = backend(1, 2)
        backend.ffi.action(stops) { "[]" }
        backend.repository.recover()
        assertEquals(listOf(1, 2), backend.shown)
        assertEquals(listOf(1, 2), backend.saved())
    }

    @Test
    fun `a stop the feed dropped goes, and the feed's order is kept`() = runTest {
        val backend = backend(1, 2, 3)
        backend.ffi.action(stops) { "[${stopJson(3)},${stopJson(1)}]" }
        backend.repository.recover()
        assertEquals(listOf(3, 1), backend.shown)
        assertEquals(listOf(3, 1), backend.saved())
    }

    @Test
    fun `the same stops again don't reach the screens`() = runTest {
        val first = backend()
        first.ffi.action(stops) { "[${stopJson(3)},${stopJson(1)}]" }
        first.repository.recover()

        val next = backend()
        next.stopDao.rows = first.stopDao.rows
        next.ffi.action(stops) { "[${stopJson(3)},${stopJson(1)}]" }
        val emitted = mutableListOf<List<PlainStop>>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { next.repository.allStops.collect(emitted::add) }
        next.repository.recover()
        assertEquals(listOf(emptyList(), first.repository.allStops.value), emitted)
    }

    @Test
    fun `a moved or renamed stop replaces the saved one`() = runTest {
        val backend = backend()
        backend.stopDao.rows = listOf(localStop(1, name = "Old name"))
        backend.ffi.action(stops) { "[${stopJson(1)}]" }
        backend.repository.recover()
        assertEquals("Stop 1", backend.repository.allStops.value.single().stopName)
        assertEquals(backend.repository.allStops.value, backend.stopDao.all().map { it.toDto() })
    }

    @Test
    fun `saved stops that can't be read fall back to the network`() = runTest {
        val backend = backend()
        backend.stopDao.readError = IOException("malformed")
        backend.ffi.action(stops) { "[${stopJson(1)}]" }
        backend.repository.recover()
        assertEquals(listOf(1), backend.shown)
        assertEquals(1, backend.reported("cache.stops").size)
    }

    @Test
    fun `lines on screen stay when a refresh adds a station and its lines fail`() = runTest {
        val backend = backend(1)
        backend.ffi.action(stops) { throw ClientException.ServerException("down") }
        backend.ffi.action("actions:getStopRoutes") { stopRoutesJson(1) }
        val viewModel = StationSearchViewModel(backend.repository, UnconfinedTestDispatcher(testScheduler))
        backgroundScope.launch { viewModel.stations.collect {} }
        backend.repository.start()
        runCurrent()
        assertEquals(setOf(1), viewModel.stations.value!!.lines!!.keys)

        backend.ffi.action(stops) { "[${stopJson(1)},${stopJson(2)}]" }
        backend.ffi.action("actions:getStopRoutes") { throw ClientException.ServerException("down") }
        backend.repository.recover()
        runCurrent()
        assertEquals(listOf(1, 2), backend.shown)
        assertEquals(setOf(1), viewModel.stations.value!!.lines!!.keys)
    }

    // once a day

    /** The phone [later], after a launch that downloaded [ids]; the feed has 1 and 2 by then. */
    private suspend fun TestScope.relaunch(vararg ids: Int, later: Long): FakeBackend {
        val first = backend()
        first.ffi.action(stops) { ids.joinToString(",", "[", "]", transform = ::stopJson) }
        first.repository.recover()
        return FakeBackend(backgroundScope, now = first.now + later, prefs = first.prefs).apply {
            stopDao.rows = first.stopDao.rows
            ffi.action(stops) { "[${stopJson(1)},${stopJson(2)}]" }
        }
    }

    @Test
    fun `a launch within a day shows the saved stops and downloads none`() = runTest {
        val backend = relaunch(1, later = CacheTtl.STOPS_MS - 1)
        backend.repository.start()
        advanceTimeBy(60_000)
        assertEquals(listOf(1), backend.shown)
        assertEquals(0, backend.ffi.calls(stops))
    }

    @Test
    fun `a day later, or after the clock went back, the stops download again`() = runTest {
        for (later in listOf(CacheTtl.STOPS_MS, -1L)) {
            val backend = relaunch(1, later = later)
            backend.repository.recover()
            assertEquals(listOf(1, 2), backend.shown)
            assertEquals(listOf(1, 2), backend.saved())
        }
    }

    @Test
    fun `the same stops again count as downloaded today`() = runTest {
        val old = relaunch(1, 2, later = CacheTtl.STOPS_MS)
        old.repository.recover()
        assertEquals(1, old.ffi.calls(stops))
        val next = FakeBackend(backgroundScope, now = old.now + 1, prefs = old.prefs)
        next.stopDao.rows = old.stopDao.rows
        next.repository.recover()
        assertEquals(0, next.ffi.calls(stops))
    }

    @Test
    fun `stops saved without a download time download again`() = runTest {
        val backend = backend(1)
        backend.repository.recover()
        assertEquals(1, backend.ffi.calls(stops))
    }

    @Test
    fun `a session open for days downloads the stops again when it comes back`() = runTest {
        val backend = relaunch(1, later = 1)
        backend.repository.recover()
        assertEquals(0, backend.ffi.calls(stops))
        backend.now += CacheTtl.STOPS_MS
        backend.repository.recover()
        assertEquals(listOf(1, 2), backend.shown)
        backend.repository.recover()
        assertEquals(1, backend.ffi.calls(stops))
    }

    @Test
    fun `a refresh that fails is not counted as today's`() = runTest {
        val backend = relaunch(1, later = CacheTtl.STOPS_MS)
        backend.ffi.action(stops) { throw ClientException.ServerException("down") }
        backend.repository.recover()
        assertEquals(listOf(1), backend.shown)
        backend.ffi.action(stops) { "[${stopJson(1)},${stopJson(2)}]" }
        backend.repository.recover()
        assertEquals(listOf(1, 2), backend.shown)
    }

    @Test
    fun `a fresh time with an empty table still downloads`() = runTest {
        val backend = relaunch(1, later = 1)
        backend.stopDao.rows = emptyList()
        backend.repository.recover()
        assertEquals(listOf(1, 2), backend.shown)
    }

    @Test
    fun `opening a station the saved list lacks downloads it, at most hourly`() = runTest {
        val backend = relaunch(1, later = CacheTtl.STOPS_MISSING_ONE_MS)
        backend.repository.refreshStopsIfMissing(1)
        assertEquals(0, backend.ffi.calls(stops))
        backend.repository.refreshStopsIfMissing(2)
        assertEquals(listOf(1, 2), backend.shown)
        backend.repository.refreshStopsIfMissing(3) // not in the feed either
        assertEquals(1, backend.ffi.calls(stops))
    }

    @Test
    fun `a missing station whose download failed arrives on the next recovery`() = runTest {
        val backend = relaunch(1, later = CacheTtl.STOPS_MISSING_ONE_MS)
        backend.ffi.action(stops) { throw ClientException.ServerException("down") }
        backend.repository.refreshStopsIfMissing(2)
        assertEquals(listOf(1), backend.shown)
        backend.ffi.action(stops) { "[${stopJson(1)},${stopJson(2)}]" }
        backend.repository.recover()
        assertEquals(listOf(1, 2), backend.shown)
    }

    @Test
    fun `any station opened on the map asks for a list that has it`() = runTest {
        val backend = relaunch(1, later = CacheTtl.STOPS_MISSING_ONE_MS)
        backend.repository.recover()
        val map = MapViewModel(backend.repository, linesOnMap = flowOf(false), openOnLockScreen = {}, track = {})
        map.openStation(PlainStop.unlocated(2, "New"), AnalyticsEvent.StopViewOrigin.Favorites)
        advanceTimeBy(5_001) // no bus feed answers here
        assertEquals(listOf(1, 2), backend.shown)
    }

    @Test
    fun `a save that failed is made up for by the next download of the same stops`() = runTest {
        val backend = relaunch(1, later = CacheTtl.STOPS_MS)
        backend.stopDao.writeError = IOException("disk full")
        backend.repository.recover()
        assertEquals(listOf(1, 2), backend.shown)
        assertEquals(listOf(1), backend.saved())

        backend.stopDao.writeError = null
        backend.now += CacheTtl.STOPS_MS
        backend.repository.recover()
        assertEquals(listOf(1, 2), backend.saved())
    }

    @Test
    fun `a list that lost many stations is asked for again an hour later, then trusted`() = runTest {
        val backend = relaunch(1, 2, 3, later = CacheTtl.STOPS_MS)
        backend.repository.recover()
        assertEquals(listOf(1, 2), backend.shown)
        backend.now += CacheTtl.STOPS_MISSING_ONE_MS - 1
        backend.repository.recover()
        assertEquals(1, backend.ffi.calls(stops))
        backend.now += 1
        backend.repository.recover()
        assertEquals(2, backend.ffi.calls(stops))
        backend.now += CacheTtl.STOPS_MS - 1
        backend.repository.recover()
        assertEquals(2, backend.ffi.calls(stops))
    }

    @Test
    fun `a station the feed never has is asked for once an hour however often it opens`() = runTest {
        val backend = relaunch(1, later = CacheTtl.STOPS_MISSING_ONE_MS)
        repeat(20) { launch { backend.repository.refreshStopsIfMissing(99) } }
        advanceTimeBy(10_000)
        assertEquals(1, backend.ffi.calls(stops))
    }

    private fun stopRoutesJson(stopId: Int) =
        """[{"stopId":$stopId.0,"routes":[{"routeId":25.0,"routeShortName":"25","routeType":3.0}]}]"""

    @Test
    fun `lines per station that failed offline load once the backend is back`() = runTest {
        val backend = backend(1)
        backend.ffi.action(stops) { "[${stopJson(1)}]" }
        backend.ffi.action("actions:getStopRoutes") { throw ClientException.ServerException("down") }
        val viewModel = StationSearchViewModel(backend.repository, UnconfinedTestDispatcher(testScheduler))
        backgroundScope.launch { viewModel.stations.collect {} }
        backend.repository.start()
        runCurrent()
        assertTrue(viewModel.stations.value!!.lines!!.isEmpty())

        // the stops come back the same, so they alone wouldn't ask again
        backend.ffi.action("actions:getStopRoutes") { stopRoutesJson(1) }
        backend.ffi.pushSocket(WebSocketState.CONNECTING)
        backend.ffi.pushSocket(WebSocketState.CONNECTED)
        advanceTimeBy(11_000)
        assertEquals(listOf("25"), viewModel.stations.value!!.lines!!.getValue(1).map { it.routeShortName })
    }
}
