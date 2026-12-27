package com.mihaicrisan.busucluj.data

import com.mihaicrisan.busucluj.data.convex.HeartbeatHolder
import com.mihaicrisan.busucluj.data.convex.ReadKey
import com.mihaicrisan.busucluj.data.convex.ReadTimeoutException
import com.mihaicrisan.busucluj.data.convex.dto.PlainStop
import com.mihaicrisan.busucluj.data.convex.dto.RouteBundle
import com.mihaicrisan.busucluj.data.convex.retryingDroppedChannel
import dev.convex.android.ClientException
import dev.convex.android.ConvexError
import dev.convex.android.InternalError
import dev.convex.android.ServerError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.SerializationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import kotlin.reflect.typeOf

@OptIn(ExperimentalCoroutinesApi::class)
class ConvexReadRetryTest {
    private val ffi = FakeFfi()
    private val convex = convexOver(ffi)

    /** Fails with [error] for the first [times] calls, then answers [reply]. */
    private fun failing(name: String, times: Int, error: () -> Exception = { droppedChannel }, reply: String = "[]") =
        ffi.action(name) { if (ffi.calls(name) <= times) throw error() else reply }

    private suspend inline fun <reified E : Throwable> assertThrows(block: () -> Unit): E {
        try {
            block()
        } catch (e: Throwable) {
            if (e is E) return e
            throw e
        }
        fail("expected ${E::class.simpleName}")
        error("unreachable")
    }

    @Test
    fun `a dropped channel once then an answer takes two calls`() = runTest {
        failing("actions:getAllStops", times = 1)
        assertEquals(emptyList<Any>(), convex.getAllStops())
        assertEquals(2, ffi.calls("actions:getAllStops"))
    }

    @Test
    fun `a dropped channel twice then an answer takes three calls`() = runTest {
        failing("actions:getAllStops", times = 2)
        convex.getAllStops()
        assertEquals(3, ffi.calls("actions:getAllStops"))
    }

    @Test
    fun `a channel that stays dropped gives up after exactly three calls`() = runTest {
        failing("actions:getAllStops", times = Int.MAX_VALUE)
        val error = assertThrows<InternalError> { convex.getAllStops() }
        assertEquals("channel closed", error.message)
        assertEquals(3, ffi.calls("actions:getAllStops"))
    }

    @Test
    fun `an action lost in flight is retried like a dropped channel`() = runTest {
        failing("actions:getAllStops", times = 2, error = { lostInFlight })
        assertEquals(emptyList<Any>(), convex.getAllStops())
        assertEquals(3, ffi.calls("actions:getAllStops"))
    }

    @Test
    fun `an action that stays lost in flight gives up after three calls as the SDK's ServerError`() = runTest {
        failing("actions:getAllStops", times = Int.MAX_VALUE, error = { lostInFlight })
        val error = assertThrows<ServerError> { convex.getAllStops() }
        assertEquals("Connection lost while action was in flight", error.message)
        assertEquals(3, ffi.calls("actions:getAllStops"))
    }

    @Test
    fun `retries wait 500ms then 2s, stretched by at most a quarter`() = runTest {
        val attemptsAt = mutableListOf<Long>()
        ffi.action("actions:getAllStops") {
            attemptsAt += testScheduler.currentTime
            if (attemptsAt.size < 3) throw droppedChannel else "[]"
        }
        convex.getAllStops()
        val firstWait = attemptsAt[1] - attemptsAt[0]
        val secondWait = attemptsAt[2] - attemptsAt[1]
        assertTrue("first wait $firstWait", firstWait in 500..625)
        assertTrue("second wait $secondWait", secondWait in 2_000..2_500)
    }

    @Test
    fun `errors other than a dropped channel are not retried`() = runTest {
        val errors = listOf<() -> Exception>(
            { ClientException.InternalException("socket reset") },
            { ClientException.ServerException("boom") },
            { ClientException.ServerException("Authentication changed before the request completed") },
            { ClientException.InternalException("Connection lost while action was in flight") },
            { ClientException.ConvexException("\"bad\"") },
        )
        errors.forEachIndexed { index, error ->
            val name = "actions:getRouteSchedule"
            ffi.calls.clear()
            failing(name, times = Int.MAX_VALUE, error = error)
            runCatching { convex.getRouteSchedule("$index") }
            assertEquals("error #$index", 1, ffi.calls(name))
        }
    }

    @Test
    fun `server and application errors surface as the SDK's types after one call`() = runTest {
        failing("actions:getAllRoutes", times = 1, error = { ClientException.ServerException("boom") })
        assertThrows<ServerError> { convex.getAllRoutes() }
        failing("actions:getAllStops", times = 1, error = { ClientException.ConvexException("{}") })
        assertThrows<ConvexError> { convex.getAllStops() }
        assertEquals(1, ffi.calls("actions:getAllRoutes"))
        assertEquals(1, ffi.calls("actions:getAllStops"))
    }

    @Test
    fun `a backend that can't encode shapes is asked for the points`() = runTest {
        ffi.action("actions:getRouteBundle") { args ->
            if ("encodedShapes" in args || "includeStops" in args) {
                throw ClientException.ServerException("Server Error\nArgumentValidationError: Object contains extra field `encodedShapes`")
            }
            bundleJson(1, activeDirection = 0, stopIds = emptyList(), shapes = listOf(tripShapeJson(1, 0, "1_0", points = 3)))
        }
        assertEquals(3, convex.getRouteBundle(1)?.shapes?.single()?.coordinates()?.size)
        assertEquals(2, ffi.calls("actions:getRouteBundle"))

        ffi.action("actions:getRouteBundle") { throw ClientException.ServerException("boom") }
        assertThrows<ServerError> { convex.getRouteBundle(2) }
        assertEquals("any other error isn't asked again", 3, ffi.calls("actions:getRouteBundle"))
    }

    @Test
    fun `an unreadable polyline is a failed read`() = runTest {
        val shape = tripShapeJson(1, 0, "1_0", points = 0).replace("\"points\":[]", "\"points\":[],\"polyline\":\"_trex\"")
        ffi.action("actions:getRouteBundle") { bundleJson(1, activeDirection = 0, stopIds = emptyList(), shapes = listOf(shape)) }
        assertThrows<InternalError> { convex.getRouteBundle(1) }
    }

    @Test
    fun `a reply that can't be decoded is not retried`() = runTest {
        ffi.action("actions:getAllStops") { "{}" }
        val error = assertThrows<InternalError> { convex.getAllStops() }
        assertTrue(generateSequence(error.cause) { it.cause }.any { it is SerializationException })
        assertEquals(1, ffi.calls("actions:getAllStops"))
    }

    @Test
    fun `every read action retries a dropped channel`() = runTest {
        val reads = mapOf<String, suspend () -> Any?>(
            "actions:getAllRoutes" to { convex.getAllRoutes() },
            "actions:getAllStops" to { convex.getAllStops() },
            "actions:getRouteBundle" to { convex.getRouteBundle(1) },
            "actions:getRouteSchedule" to { convex.getRouteSchedule("1") },
            "actions:getDaySchedules" to { convex.getDaySchedules("lv") },
            "actions:getStopRoutes" to { convex.getStopRoutes(listOf(1)) },
            "actions:getStopRouteIds" to { convex.getStopRouteIds(listOf(1)) },
        )
        reads.forEach { (name, read) ->
            failing(name, times = 1, reply = if (name == "actions:getRouteBundle") "null" else "[]")
            read()
            assertEquals(name, 2, ffi.calls(name))
        }
    }

    @Test
    fun `the heartbeat mutation is never retried`() = runTest {
        ffi.mutationError = droppedChannel
        val convex = convexOver(ffi, backgroundScope)
        convex.startHeartbeat(HeartbeatHolder.APP)
        runCurrent()
        assertEquals(1, ffi.mutations)
        // a retry would come 500-625ms later; the next heartbeat only after 60s
        advanceTimeBy(59_999)
        assertEquals(1, ffi.mutations)
        advanceTimeBy(2)
        assertEquals(2, ffi.mutations)
        convex.stopHeartbeat(HeartbeatHolder.APP)
    }

    @Test
    fun `the heartbeat runs until its last holder lets go`() = runTest {
        val convex = convexOver(ffi, backgroundScope)
        convex.startHeartbeat(HeartbeatHolder.APP)
        convex.startHeartbeat(HeartbeatHolder.LIVE_WATCH)
        runCurrent()
        assertEquals(1, ffi.mutations)
        convex.stopHeartbeat(HeartbeatHolder.APP)
        advanceTimeBy(60_001)
        assertEquals(2, ffi.mutations)
        convex.stopHeartbeat(HeartbeatHolder.LIVE_WATCH)
        advanceTimeBy(120_000)
        assertEquals(2, ffi.mutations)
    }

    @Test
    fun `cancelling during the wait stops the retries`() = runTest {
        failing("actions:getAllStops", times = Int.MAX_VALUE)
        val read = launch { runCatching { convex.getAllStops() } }
        advanceTimeBy(100)
        read.cancel()
        advanceTimeBy(10_000)
        assertEquals(1, ffi.calls("actions:getAllStops"))
    }

    @Test
    fun `an answer that lands after the caller was cancelled is dropped`() = runTest {
        var published: String? = null
        val read = launch {
            published = retryingDroppedChannel {
                currentCoroutineContext().cancel()
                "late"
            }
        }
        runCurrent()
        assertTrue(read.isCancelled)
        assertNull(published)
    }

    @Test
    fun `a read the backend never answers gives up after 30s, without a retry`() = runTest {
        ffi.action("actions:getAllStops") { awaitCancellation() }
        val read = async { runCatching { convex.getAllStops() } }
        advanceTimeBy(29_999)
        runCurrent()
        assertTrue(read.isActive)
        advanceTimeBy(2)
        runCurrent()
        assertTrue(read.isCompleted)
        assertTrue(read.await().exceptionOrNull() is ReadTimeoutException)
        advanceTimeBy(60_000)
        assertEquals(1, ffi.calls("actions:getAllStops"))
    }

    @Test
    fun `a slow answer inside the deadline still lands`() = runTest {
        ffi.action("actions:getAllStops") {
            delay(29_000)
            "[${stopJson(1)}]"
        }
        assertEquals(1, convex.getAllStops().single().stopId)
    }

    @Test
    fun `a timed out read is not mistaken for cancellation`() = runTest {
        ffi.action("actions:getAllStops") { awaitCancellation() }
        val error = runCatching { convex.getAllStops() }.exceptionOrNull()
        assertTrue(error is ReadTimeoutException)
        assertTrue(error !is CancellationException)
    }

    /** Every call to [name] waits on one gate, the way a half-up backend holds every reply. */
    private fun gated(name: String): CompletableDeferred<String> =
        CompletableDeferred<String>().also { gate -> ffi.action(name) { gate.await() } }

    @Test
    fun `a read after a timed out one joins its pending call instead of starting another`() = runTest {
        val reply = gated("actions:getAllStops")
        assertTrue(runCatching { convex.getAllStops() }.exceptionOrNull() is ReadTimeoutException)
        val recovery = async { convex.getAllStops() }
        runCurrent()
        reply.complete("[${stopJson(1)}]")
        assertEquals(1, recovery.await().single().stopId)
        assertEquals(1, ffi.calls("actions:getAllStops"))
    }

    @Test
    fun `cancelling a caller leaves the shared call running for the next one`() = runTest {
        val reply = gated("actions:getAllStops")
        val first = launch { convex.getAllStops() }
        runCurrent()
        first.cancel()
        val second = async { convex.getAllStops() }
        runCurrent()
        reply.complete("[${stopJson(1)}]")
        assertEquals(1, second.await().single().stopId)
        assertEquals(1, ffi.calls("actions:getAllStops"))
    }

    @Test
    fun `a completed read lets the next one start a new call`() = runTest {
        convex.getAllStops()
        convex.getAllStops()
        assertEquals(2, ffi.calls("actions:getAllStops"))
    }

    @Test
    fun `a failed read lets the retry start a new call`() = runTest {
        failing("actions:getAllStops", times = 1)
        convex.getAllStops()
        assertEquals(2, ffi.calls("actions:getAllStops"))
    }

    @Test
    fun `only the same read shares a call`() = runTest {
        val reply = gated("actions:getRouteSchedule")
        val reads = listOf("1", "1", "2").map { async { convex.getRouteSchedule(it) } }
        runCurrent()
        reply.complete("[]")
        reads.awaitAll()
        assertEquals(2, ffi.calls("actions:getRouteSchedule"))
    }

    @Test
    fun `args order doesn't change which read it is`() {
        val type = typeOf<List<PlainStop>>()
        assertEquals(
            ReadKey("actions:getRouteBundle", linkedMapOf("routeId" to 1.0, "includeShapes" to true), type),
            ReadKey("actions:getRouteBundle", linkedMapOf("includeShapes" to true, "routeId" to 1.0), type),
        )
        assertNotEquals(
            ReadKey("actions:getRouteBundle", mapOf("routeId" to 1.0), type),
            ReadKey("actions:getRouteBundle", mapOf("routeId" to 1.0), typeOf<RouteBundle?>()),
        )
    }
}
