package com.mihaicrisan.busucluj.feature.schedules

import com.mihaicrisan.busucluj.data.FakeBackend
import com.mihaicrisan.busucluj.data.bundleJson
import com.mihaicrisan.busucluj.data.localSchedule
import com.mihaicrisan.busucluj.data.scheduleJson
import com.mihaicrisan.busucluj.data.stopRoutesJson
import dev.convex.android.ClientException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The full-screen line detail Search and Schedules both open. */
@OptIn(ExperimentalCoroutinesApi::class)
class LineDetailLoaderTest {
    private val bundles = "actions:getRouteBundle"
    private val schedule = "actions:getRouteSchedule"
    private val connections = "actions:getStopRoutes"
    private val down = ClientException.ServerException("down")

    private var bundleDown = false
    private var otherDirectionDown = false
    private var scheduleDown = false
    private var connectionsDown = false

    private fun TestScope.loader(): Pair<FakeBackend, LineDetailLoader> {
        val backend = FakeBackend(backgroundScope)
        backend.ffi.action(bundles) { args ->
            when (val trip = args["tripId"]) {
                null -> if (bundleDown) throw down else bundleJson(1, activeDirection = 0, stopIds = listOf(10))
                else -> {
                    if (otherDirectionDown) throw down
                    bundleJson(1, activeDirection = trip.trim('"').removePrefix("trip-").toInt(), stopIds = listOf(21))
                }
            }
        }
        backend.ffi.action(schedule) { if (scheduleDown) throw down else "[${scheduleJson("1", "lv")}]" }
        backend.ffi.action(connections) { if (connectionsDown) throw down else stopRoutesJson(listOf(10, 21)) }
        return backend to LineDetailLoader(1, "1", backend.repository, backgroundScope)
    }

    @Test
    fun `a failed bundle ends loading, then loads on recovery without refetching the timetable`() = runTest {
        bundleDown = true
        val (backend, loader) = loader()
        loader.load()
        assertFalse(loader.state.value.isLoading)
        assertNull(loader.state.value.bundle)
        assertEquals(1, loader.state.value.schedule.size)

        bundleDown = false
        loader.load()
        assertNotNull(loader.state.value.bundle)
        assertEquals(setOf(0, 1), loader.state.value.directionStops.keys)
        assertEquals(1, backend.ffi.calls(schedule))
    }

    @Test
    fun `a failed direction, timetable or connection lookup each retry alone`() = runTest {
        otherDirectionDown = true
        scheduleDown = true
        connectionsDown = true
        val (backend, loader) = loader()
        loader.load()
        assertEquals(setOf(0), loader.state.value.directionStops.keys)
        assertTrue(loader.state.value.schedule.isEmpty())
        assertTrue(loader.state.value.stopRoutes.isEmpty())

        otherDirectionDown = false
        scheduleDown = false
        connectionsDown = false
        loader.load()
        assertEquals(setOf(0, 1), loader.state.value.directionStops.keys)
        assertEquals(1, loader.state.value.schedule.size)
        assertEquals(setOf(10, 21), loader.state.value.stopRoutes.keys)
        assertEquals("the initial bundle loaded the first time", 1, backend.ffi.callArgs.count { it.first == bundles && "tripId" !in it.second })
    }

    @Test
    fun `a cached timetable shows while a failed refresh retries`() = runTest {
        scheduleDown = true
        val (backend, loader) = loader()
        backend.scheduleDao.rows = listOf(localSchedule("1", "lv", cachedAt = 0))
        loader.load()
        assertEquals(listOf("05:45"), loader.state.value.schedule.single().inDepartures)

        scheduleDown = false
        loader.load()
        assertEquals(listOf("05:30", "06:10"), loader.state.value.schedule.single().inDepartures)
        assertEquals(2, backend.ffi.calls(schedule))
    }

    @Test
    fun `once everything loaded, recovery fetches nothing`() = runTest {
        val (backend, loader) = loader()
        loader.load()
        val calls = backend.ffi.callArgs.size
        loader.load()
        assertEquals(calls, backend.ffi.callArgs.size)
    }

    @Test
    fun `a recovery during a pass joins it`() = runTest {
        val (backend, loader) = loader()
        val gate = CompletableDeferred<Unit>()
        backend.ffi.action(bundles) { gate.await(); bundleJson(1, activeDirection = 0, stopIds = listOf(10)) }
        val first = launch { loader.load() }
        runCurrent()
        first.cancel()
        launch { loader.load() }
        runCurrent()
        gate.complete(Unit)
        runCurrent()
        assertNotNull(loader.state.value.bundle)
        assertEquals(1, backend.ffi.callArgs.count { it.first == bundles && "tripId" !in it.second })
    }
}
