package com.mihaicrisan.busucluj.data

import com.mihaicrisan.busucluj.data.model.StationLine
import com.mihaicrisan.busucluj.telemetry.ErrorCategory
import com.mihaicrisan.busucluj.telemetry.errorCategory
import dev.convex.android.ClientException
import dev.convex.android.InternalError
import dev.convex.android.QuerySubscriber
import dev.convex.android.ServerError
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ConvexSubscriptionRecoveryTest {
    private val vehicle = """{"_id":"v1","latitude":46.77,"longitude":23.59,"routeId":1.0,"routeShortName":"1","routeType":3.0}"""

    private fun TestScope.backend() = FakeBackend(backgroundScope)

    /** When each subscribe call happened, in virtual ms. */
    private fun TestScope.recordSubscribes(backend: FakeBackend, script: suspend (attempt: Int, QuerySubscriber) -> Unit): List<Long> {
        val at = mutableListOf<Long>()
        backend.ffi.onSubscribe = { _, attempt, subscriber ->
            at += testScheduler.currentTime
            script(attempt, subscriber)
        }
        return at
    }

    @Test
    fun `a subscription that can't be set up backs off 2s doubling to 30s and reports on the third failure`() = runTest {
        val backend = backend()
        val at = recordSubscribes(backend) { _, _ -> throw droppedChannel }
        backend.repository.start()
        runCurrent()
        advanceTimeBy(150_001)
        assertEquals(listOf(0L, 2_000, 6_000, 14_000, 30_000, 60_000, 90_000, 120_000, 150_000), at)
        val reported = backend.reported("vehicles.subscribe")
        assertEquals(1, reported.size)
        assertEquals(ErrorCategory.TRANSPORT, errorCategory(reported.single()))
    }

    @Test
    fun `a decode failure after a transport outage still reports, without an update in between`() = runTest {
        val backend = backend()
        val at = recordSubscribes(backend) { attempt, subscriber ->
            if (attempt <= 3) throw droppedChannel else subscriber.onUpdate("{}")
        }
        backend.repository.start()
        runCurrent()
        advanceTimeBy(60_001)
        assertEquals(listOf(0L, 2_000, 6_000, 14_000, 30_000, 60_000), at)
        val reported = backend.reported("vehicles.subscribe").map(::errorCategory)
        assertEquals(listOf(ErrorCategory.TRANSPORT, ErrorCategory.DECODE), reported)
    }

    @Test
    fun `a query error doesn't start the backoff over, so a broken stream still backs off and reports`() = runTest {
        val backend = backend()
        val at = recordSubscribes(backend) { _, subscriber ->
            subscriber.onError("server unavailable", null)
            subscriber.onUpdate("{}")
        }
        backend.repository.start()
        runCurrent()
        advanceTimeBy(30_001)
        assertEquals(listOf(0L, 2_000, 6_000, 14_000, 30_000), at)
        val reported = backend.reported("vehicles.subscribe").map(::errorCategory)
        assertEquals(listOf(ErrorCategory.SERVER, ErrorCategory.DECODE), reported)
    }

    @Test
    fun `a lone drop resubscribes without reporting`() = runTest {
        val backend = backend()
        recordSubscribes(backend) { attempt, subscriber ->
            if (attempt == 1) throw droppedChannel else subscriber.onUpdate("[$vehicle]")
        }
        backend.repository.start()
        runCurrent()
        advanceTimeBy(2_001)
        assertEquals(1, backend.repository.vehicles.value.size)
        assertEquals(emptyList<Throwable>(), backend.reports)
    }

    @Test
    fun `an update starts the backoff over`() = runTest {
        val backend = backend()
        val at = recordSubscribes(backend) { attempt, subscriber ->
            when (attempt) {
                3 -> {
                    subscriber.onUpdate("[$vehicle]")
                    subscriber.onUpdate("{}")
                }
                else -> throw droppedChannel
            }
        }
        backend.repository.start()
        runCurrent()
        advanceTimeBy(8_001)
        // fails at 0 and 2s, the 6s subscription delivers then breaks: back to 2s
        assertEquals(listOf(0L, 2_000, 6_000, 8_000), at)
        assertEquals(emptyList<Throwable>(), backend.reports)
    }

    @Test
    fun `an update that can't be decoded resubscribes and reports as decode, not cancellation`() = runTest {
        val backend = backend()
        val at = recordSubscribes(backend) { _, subscriber -> subscriber.onUpdate("{}") }
        backend.repository.start()
        runCurrent()
        advanceTimeBy(6_001)
        assertEquals(3, at.size)
        val reported = backend.reported("vehicles.subscribe")
        assertEquals(1, reported.size)
        assertEquals(ErrorCategory.DECODE, errorCategory(reported.single()))
    }

    @Test
    fun `stopping cancels the subscription for good, with nothing reported`() = runTest {
        val backend = backend()
        val at = recordSubscribes(backend) { _, subscriber -> subscriber.onUpdate("[$vehicle]") }
        backend.repository.start()
        runCurrent()
        backend.repository.stop()
        advanceTimeBy(120_000)
        assertEquals(1, at.size)
        assertEquals(0, backend.ffi.openSubscriptions)
        assertEquals(emptyList<Throwable>(), backend.reports)
    }

    @Test
    fun `a query error keeps the one subscription open`() = runTest {
        val backend = backend()
        val at = recordSubscribes(backend) { _, subscriber -> subscriber.onError("server unavailable", null) }
        backend.repository.start()
        runCurrent()
        advanceTimeBy(60_000)
        assertEquals(1, at.size)
        assertEquals(1, backend.ffi.openSubscriptions)
        assertTrue(backend.reported("vehicles.subscribe").single() is ServerError)
    }

    @Test
    fun `station lines resubscribe on a decode failure and stop with their collector`() = runTest {
        val backend = backend()
        val arrival = """{"vehicleId":"v1","routeId":1.0,"routeShortName":"1","routeType":3.0,"tripId":"t","headsign":"H","etaMinutes":4.0,"stopsAway":2.0,"positionAt":${System.currentTimeMillis()}.0}"""
        val at = recordSubscribes(backend) { attempt, subscriber ->
            subscriber.onUpdate(if (attempt == 1) "{}" else "[$arrival]")
        }
        var received = emptyList<Any>()
        val collector = launch { backend.repository.stationLines(42).collect { received = it.orEmpty() } }
        runCurrent()
        advanceTimeBy(2_001)
        assertEquals(1, received.size)
        assertEquals(2, at.size)

        collector.cancel()
        runCurrent()
        advanceTimeBy(60_000)
        assertEquals(2, at.size)
        assertEquals(0, backend.ffi.openSubscriptions)
        assertEquals(emptyList<Throwable>(), backend.reports)
    }

    @Test
    fun `station lines retry a failed timetable read and show its passes`() = runTest {
        val backend = backend()
        val pass = """{"routeId":35.0,"routeShortName":"35","routeType":3.0,"tripId":"35_0","directionId":0.0,""" +
            """"headsign":"Zorilor","time":"08:41","at":${System.currentTimeMillis() + 10 * 60_000}.0}"""
        backend.ffi.action("actions:getStopTimetable") {
            if (backend.ffi.calls("actions:getStopTimetable") == 1) throw ClientException.ServerException("down") else "[$pass]"
        }
        recordSubscribes(backend) { _, subscriber -> subscriber.onUpdate("[]") }
        var received: List<StationLine>? = null
        val collector = launch { backend.repository.stationLines(42).collect { received = it } }
        runCurrent()
        assertEquals(emptyList<StationLine>(), received)
        advanceTimeBy(2_001)
        assertEquals(listOf("35_0"), received?.map { it.tripId })
        assertEquals(2, backend.ffi.calls("actions:getStopTimetable"))
        collector.cancel()
    }

    @Test
    fun `the service surfaces an undecodable update as an InternalError`() = runTest {
        val ffi = FakeFfi().apply { onSubscribe = { _, _, subscriber -> subscriber.onUpdate("{}") } }
        val error = runCatching { convexOver(ffi).stopArrivals(1).first() }.exceptionOrNull()
        assertTrue("got $error", error is InternalError)
    }

    @Test
    fun `resubscribe backoff doubles to 30s, reports from the third failure on, and resets on an update`() {
        val resubscribe = Resubscribe()
        val delays = mutableListOf<Long>()
        val reports = (1..6).map {
            val report = resubscribe.failed()
            delays += resubscribe.delayMs
            resubscribe.waited()
            report
        }
        assertEquals(listOf(2_000L, 4_000, 8_000, 16_000, 30_000, 30_000), delays)
        assertEquals(listOf(false, false, true, true, true, true), reports)

        resubscribe.received()
        assertEquals(2_000L, resubscribe.delayMs)
        assertEquals(listOf(false, false, true), (1..3).map { resubscribe.failed() })
    }
}
