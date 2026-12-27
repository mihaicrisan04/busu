package com.mihaicrisan.busucluj.data

import com.mihaicrisan.busucluj.data.convex.dto.PlainStop
import com.mihaicrisan.busucluj.data.local.toDto
import com.mihaicrisan.busucluj.feature.search.StationSearchViewModel
import dev.convex.android.ClientException
import dev.convex.android.QuerySubscriber
import dev.convex.android.WebSocketState
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
    fun `the same stops again reach neither the screens nor the disk`() = runTest {
        val first = backend()
        first.ffi.action(stops) { "[${stopJson(3)},${stopJson(1)}]" }
        first.repository.recover()
        assertEquals(1, first.stopDao.writes)

        val next = backend()
        next.stopDao.rows = first.stopDao.rows
        next.ffi.action(stops) { "[${stopJson(3)},${stopJson(1)}]" }
        val emitted = mutableListOf<List<PlainStop>>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { next.repository.allStops.collect(emitted::add) }
        next.repository.recover()
        assertEquals(listOf(emptyList(), first.repository.allStops.value), emitted)
        assertEquals(0, next.stopDao.writes)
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
        val viewModel = StationSearchViewModel(backend.repository)
        backgroundScope.launch { viewModel.stopLines.collect {} }
        backend.repository.start()
        runCurrent()
        assertEquals(setOf(1), viewModel.stopLines.value!!.keys)

        backend.ffi.action(stops) { "[${stopJson(1)},${stopJson(2)}]" }
        backend.ffi.action("actions:getStopRoutes") { throw ClientException.ServerException("down") }
        backend.repository.recover()
        runCurrent()
        assertEquals(listOf(1, 2), backend.shown)
        assertEquals(setOf(1), viewModel.stopLines.value!!.keys)
    }

    private fun stopRoutesJson(stopId: Int) =
        """[{"stopId":$stopId.0,"routes":[{"routeId":25.0,"routeShortName":"25","routeType":3.0}]}]"""

    @Test
    fun `lines per station that failed offline load once the backend is back`() = runTest {
        val backend = backend(1)
        backend.ffi.action(stops) { "[${stopJson(1)}]" }
        backend.ffi.action("actions:getStopRoutes") { throw ClientException.ServerException("down") }
        val viewModel = StationSearchViewModel(backend.repository)
        backgroundScope.launch { viewModel.stopLines.collect {} }
        backend.repository.start()
        runCurrent()
        assertTrue(viewModel.stopLines.value!!.isEmpty())

        // the stops come back the same, so they alone wouldn't ask again
        backend.ffi.action("actions:getStopRoutes") { stopRoutesJson(1) }
        backend.ffi.pushSocket(WebSocketState.CONNECTING)
        backend.ffi.pushSocket(WebSocketState.CONNECTED)
        advanceTimeBy(11_000)
        assertEquals(listOf("25"), viewModel.stopLines.value!!.getValue(1).map { it.routeShortName })
    }
}
