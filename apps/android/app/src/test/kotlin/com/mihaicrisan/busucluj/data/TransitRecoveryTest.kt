package com.mihaicrisan.busucluj.data

import com.mihaicrisan.busucluj.data.local.CacheTtl
import dev.convex.android.ClientException
import dev.convex.android.WebSocketState
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TransitRecoveryTest {
    private val stops = "actions:getAllStops"
    private val routes = "actions:getAllRoutes"

    private fun TestScope.backend() = FakeBackend(backgroundScope)

    private fun FakeBackend.reconnect() {
        ffi.pushSocket(WebSocketState.CONNECTING)
        ffi.pushSocket(WebSocketState.CONNECTED)
    }

    @Test
    fun `cached routes show while the network sync is still pending`() = runTest {
        val backend = backend()
        backend.routeDao.rows = listOf(localRoute(1), localRoute(2))
        backend.ffi.action(routes) { CompletableDeferred<String>().await() }
        backend.repository.start()
        runCurrent()
        assertEquals(listOf(1, 2), backend.repository.routes.value.map { it.routeId })
        assertEquals(LoadState.LOADING, backend.repository.routesState.value)
    }

    @Test
    fun `start, reconnect and a retry button at once share one read per resource`() = runTest {
        val backend = backend()
        val gate = CompletableDeferred<Unit>()
        backend.ffi.action(stops) { gate.await(); "[${stopJson(1)}]" }
        backend.ffi.action(routes) { gate.await(); "[${routeJson(1)}]" }
        backend.repository.start()
        backend.ffi.pushSocket(WebSocketState.CONNECTED)
        launch { backend.repository.recover() }
        runCurrent()
        backend.repository.start()
        runCurrent()
        assertEquals(1, backend.ffi.calls(stops))
        assertEquals(1, backend.ffi.calls(routes))

        gate.complete(Unit)
        runCurrent()
        assertEquals(1, backend.repository.allStops.value.size)
        assertEquals(1, backend.repository.routes.value.size)
    }

    @Test
    fun `failed loads recover on reconnect, without another start`() = runTest {
        val backend = backend()
        var backendUp = false
        backend.ffi.action(stops) { if (backendUp) "[${stopJson(1)}]" else throw ClientException.ServerException("down") }
        backend.ffi.action(routes) { if (backendUp) "[${routeJson(1)}]" else throw ClientException.ServerException("down") }
        backend.repository.start()
        runCurrent()
        assertTrue(backend.repository.allStops.value.isEmpty())
        assertEquals(LoadState.FAILED, backend.repository.routesState.value)

        backendUp = true
        backend.reconnect()
        runCurrent()
        assertEquals(1, backend.repository.allStops.value.size)
        assertEquals(1, backend.repository.routes.value.size)
        assertEquals(LoadState.LOADED, backend.repository.routesState.value)
    }

    @Test
    fun `a read stuck on the dead socket is asked again once the reconnect settles`() = runTest {
        val backend = backend()
        val replayed = CompletableDeferred<Unit>()
        backend.ffi.action(stops) { replayed.await(); "[${stopJson(1)}]" }
        backend.ffi.action(routes) { "[${routeJson(1)}]" }
        backend.repository.start()
        runCurrent()

        // the reconnect's first pass joins the stuck read, which then hits its deadline
        advanceTimeBy(10_000)
        backend.reconnect()
        advanceTimeBy(21_000)
        runCurrent()
        // the core replays the read over the live socket and it answers
        replayed.complete(Unit)
        runCurrent()

        assertEquals(1, backend.repository.allStops.value.size)
        assertEquals(1, backend.ffi.calls(stops))
    }

    @Test
    fun `loaded data, even a valid empty answer, is not fetched again on reconnect`() = runTest {
        val backend = backend()
        backend.repository.start()
        runCurrent()
        backend.reconnect()
        runCurrent()
        backend.reconnect()
        runCurrent()
        assertEquals(1, backend.ffi.calls(stops))
        assertEquals(1, backend.ffi.calls(routes))
        assertEquals(LoadState.LOADED, backend.repository.routesState.value)
    }

    @Test
    fun `cached routes stay while their refresh has failed`() = runTest {
        val backend = backend()
        backend.routeDao.rows = listOf(localRoute(7))
        backend.ffi.action(routes) { throw ClientException.ServerException("down") }
        backend.repository.start()
        runCurrent()
        assertEquals(LoadState.FAILED, backend.repository.routesState.value)
        assertEquals(listOf(7), backend.repository.routes.value.map { it.routeId })
    }

    @Test
    fun `an empty route feed keeps the cache`() = runTest {
        val backend = backend()
        backend.routeDao.rows = listOf(localRoute(7))
        backend.repository.start()
        runCurrent()
        assertEquals(listOf(7), backend.repository.routes.value.map { it.routeId })
    }

    @Test
    fun `routes refresh again only once the two minute TTL lapses`() = runTest {
        val backend = backend()
        backend.ffi.action(routes) { "[${routeJson(1)}]" }
        backend.repository.recover()
        backend.now += CacheTtl.ROUTES_MS - 1
        backend.repository.recover()
        assertEquals(1, backend.ffi.calls(routes))
        backend.now += 1
        backend.repository.recover()
        assertEquals(2, backend.ffi.calls(routes))
    }

    @Test
    fun `a caller that goes away doesn't cancel the load for the others`() = runTest {
        val backend = backend()
        val gate = CompletableDeferred<Unit>()
        backend.ffi.action(stops) { gate.await(); "[${stopJson(1)}]" }
        val leaving = launch { backend.repository.recover() }
        val staying = launch { backend.repository.recover() }
        runCurrent()
        leaving.cancel()
        gate.complete(Unit)
        runCurrent()
        assertTrue(staying.isCompleted)
        assertEquals(1, backend.repository.allStops.value.size)
        assertEquals(1, backend.ffi.calls(stops))
    }

    @Test
    fun `a stop and start never runs two vehicle subscriptions`() = runTest {
        val backend = backend()
        backend.repository.start()
        backend.repository.start()
        runCurrent()
        backend.repository.stop()
        backend.repository.start()
        runCurrent()
        assertEquals(1, backend.ffi.openSubscriptions)
    }

    @Test
    fun `nothing reloads on reconnect after the activity stopped`() = runTest {
        val backend = backend()
        backend.ffi.action(stops) { throw ClientException.ServerException("down") }
        backend.repository.start()
        runCurrent()
        backend.repository.stop()
        backend.reconnect()
        runCurrent()
        assertEquals(1, backend.ffi.calls(stops))
    }

    @Test
    fun `a read that recovers on retry reports nothing, one that runs out reports once`() = runTest {
        val backend = backend()
        backend.ffi.action(stops) { if (backend.ffi.calls(stops) == 1) throw droppedChannel else "[]" }
        backend.ffi.action(routes) { throw droppedChannel }
        backend.repository.recover()
        assertEquals(2, backend.ffi.calls(stops))
        assertEquals(emptyList<Throwable>(), backend.reported("stops.fetchAll"))
        assertEquals(3, backend.ffi.calls(routes))
        assertEquals(1, backend.reported("sync.routes").size)
    }
}
