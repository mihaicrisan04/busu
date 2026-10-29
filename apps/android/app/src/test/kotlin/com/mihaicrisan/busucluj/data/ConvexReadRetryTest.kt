package com.mihaicrisan.busucluj.data

import com.mihaicrisan.busucluj.data.convex.ReadTimeoutException
import com.mihaicrisan.busucluj.data.convex.retryingDroppedChannel
import dev.convex.android.ClientException
import dev.convex.android.ConvexError
import dev.convex.android.InternalError
import dev.convex.android.ServerError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.SerializationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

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
        )
        reads.forEach { (name, read) ->
            failing(name, times = 1, reply = if (name == "actions:getRouteBundle") "null" else "[]")
            read()
            assertEquals(name, 2, ffi.calls(name))
        }
    }

    @Test
    fun `the heartbeat mutation is never retried`() = runBlocking {
        ffi.mutationError = droppedChannel
        convex.startHeartbeat()
        while (ffi.mutations == 0) Thread.sleep(10)
        // a retry would come 500-625ms later; the next heartbeat only after 60s
        Thread.sleep(900)
        convex.stopHeartbeat()
        assertEquals(1, ffi.mutations)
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
        var freed = false
        ffi.action("actions:getAllStops") {
            try {
                awaitCancellation()
            } finally {
                freed = true
            }
        }
        val read = async { runCatching { convex.getAllStops() } }
        advanceTimeBy(29_999)
        runCurrent()
        assertTrue(read.isActive)
        advanceTimeBy(2)
        runCurrent()
        assertTrue(read.isCompleted)
        assertTrue(read.await().exceptionOrNull() is ReadTimeoutException)
        assertTrue("the pending call is cancelled", freed)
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
}
