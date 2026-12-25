package com.mihaicrisan.busucluj.data

import com.mihaicrisan.busucluj.data.convex.dto.ConnectingRoute
import dev.convex.android.ClientException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The lines per stop: ids from the backend joined with the phone's own lines. */
@OptIn(ExperimentalCoroutinesApi::class)
class StopRoutesTest {
    private val ids = "actions:getStopRouteIds"
    private val full = "actions:getStopRoutes"
    private val routes = "actions:getAllRoutes"

    /** The network: line id to name, and the lines at each stop in the backend's order. */
    private var lines = mapOf(25 to "25", 3 to "3", 7 to "M31")
    private val served = mapOf(403 to listOf(25, 3), 405 to listOf(7, 3, 25), 777 to emptyList())

    private fun answer(vararg stops: Int) =
        stops.associateWith { stop -> served.getValue(stop).map { ConnectingRoute(it, lines.getValue(it), 3) } }

    private fun TestScope.backend() = FakeBackend(backgroundScope).apply {
        ffi.action(routes) { lines.entries.joinToString(",", "[", "]") { routeJson(it.key, it.value) } }
        ffi.action(ids) { args ->
            args.stopIds().joinToString(",", "[", "]") { stop ->
                (listOf(stop) + served.getValue(stop)).joinToString(",", "[", "]") { "$it.0" }
            }
        }
        ffi.action(full) { args ->
            args.stopIds().joinToString(",", "[", "]") { stop ->
                val rows = served.getValue(stop).joinToString(",") {
                    """{"routeId":$it.0,"routeShortName":"${lines.getValue(it)}","routeType":3.0}"""
                }
                """{"stopId":$stop.0,"routes":[$rows]}"""
            }
        }
    }

    private fun FakeBackend.asked(name: String) = ffi.callArgs.filter { it.first == name }.map { it.second.stopIds() }

    @Test
    fun `known lines come out as the full answer has them, without asking for it`() = runTest {
        val backend = backend()
        backend.repository.recover()
        assertEquals(answer(403, 405, 777), backend.repository.fetchStopRoutes(listOf(403, 405, 777)))
        assertEquals(0, backend.ffi.calls(full))
    }

    @Test
    fun `only stops not asked before hit the network`() = runTest {
        val backend = backend()
        backend.repository.recover()
        backend.repository.fetchStopRoutes(listOf(403, 777))
        assertEquals(answer(403, 405, 777), backend.repository.fetchStopRoutes(listOf(403, 405, 777)))
        assertEquals(listOf(listOf(403, 777), listOf(405)), backend.asked(ids))
    }

    @Test
    fun `with no lines on the phone, the served stops ask for the full answer`() = runTest {
        val backend = backend()
        assertEquals(answer(403, 405, 777), backend.repository.fetchStopRoutes(listOf(403, 405, 777)))
        assertEquals(listOf(listOf(403, 405)), backend.asked(full))

        backend.repository.fetchStopRoutes(listOf(403, 405, 777))
        assertEquals("kept", 1, backend.ffi.calls(full))
    }

    @Test
    fun `a line the phone doesn't know asks in full for its stops alone`() = runTest {
        val backend = backend()
        backend.routeDao.rows = listOf(localRoute(25), localRoute(3))
        backend.ffi.action(routes) { throw ClientException.ServerException("down") }
        backend.repository.recover()
        assertEquals(answer(403, 405, 777), backend.repository.fetchStopRoutes(listOf(403, 405, 777)))
        assertEquals(listOf(listOf(405)), backend.asked(full))
    }

    @Test
    fun `lines still loading are waited for, so a rename in them shows`() = runTest {
        val backend = backend()
        backend.routeDao.rows = listOf(localRoute(25), localRoute(3), localRoute(7, "M30"))
        val gate = CompletableDeferred<Unit>()
        backend.ffi.action(routes) { gate.await(); lines.entries.joinToString(",", "[", "]") { routeJson(it.key, it.value) } }
        backend.repository.start()
        val lookup = async { backend.repository.fetchStopRoutes(listOf(403, 405)) }
        runCurrent()
        assertFalse(lookup.isCompleted)

        gate.complete(Unit)
        assertEquals(answer(403, 405), lookup.await())
        assertEquals(0, backend.ffi.calls(full))
    }

    @Test
    fun `stops asked before don't wait for a reload of the lines`() = runTest {
        val backend = backend()
        backend.repository.recover()
        backend.repository.fetchStopRoutes(listOf(403))

        backend.now += 30L * 24 * 60 * 60 * 1000
        backend.ffi.action(routes) { CompletableDeferred<String>().await() }
        backend.repository.start()
        runCurrent()
        assertEquals(LoadState.LOADING, backend.repository.routesState.value)
        val lookup = async { backend.repository.fetchStopRoutes(listOf(403)) }
        runCurrent()
        assertTrue(lookup.isCompleted)
        assertEquals(answer(403), lookup.await())
    }

    @Test
    fun `a renamed line shows its new name once the lines reload`() = runTest {
        val backend = backend()
        backend.repository.recover()
        backend.repository.fetchStopRoutes(listOf(405))

        lines = lines + (7 to "M32")
        backend.now += 30L * 24 * 60 * 60 * 1000
        backend.repository.recover()
        assertEquals(answer(405), backend.repository.fetchStopRoutes(listOf(405)))
        assertEquals(1, backend.ffi.calls(ids))
    }

    @Test
    fun `a failed full answer fails the lookup, and the retry asks only for it`() = runTest {
        val backend = backend()
        var down = true
        backend.ffi.action(full) {
            if (down) throw ClientException.ServerException("down")
            """[{"stopId":403.0,"routes":[{"routeId":25.0,"routeShortName":"25","routeType":3.0},{"routeId":3.0,"routeShortName":"3","routeType":3.0}]}]"""
        }
        assertNull(backend.repository.fetchStopRoutes(listOf(403, 777)))
        assertEquals(1, backend.reported("stops.routes").size)

        down = false
        assertEquals(answer(403, 777), backend.repository.fetchStopRoutes(listOf(403, 777)))
        assertEquals(1, backend.ffi.calls(ids))
        assertEquals(2, backend.ffi.calls(full))
    }
}
