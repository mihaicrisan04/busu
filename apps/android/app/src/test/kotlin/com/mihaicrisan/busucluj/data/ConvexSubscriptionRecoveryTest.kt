package com.mihaicrisan.busucluj.data

import com.mihaicrisan.busucluj.data.convex.dto.StopDayLine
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

    /** When each subscribe call happened, in virtual ms; the vehicle feed's one question about the newer query stays unanswered. */
    private fun TestScope.recordSubscribes(backend: FakeBackend, script: suspend (attempt: Int, QuerySubscriber) -> Unit): List<Long> {
        val at = mutableListOf<Long>()
        backend.ffi.onSubscribe = { name, attempt, subscriber ->
            if (name != "queries:liveFleet") {
                at += testScheduler.currentTime
                script(attempt, subscriber)
            }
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
    fun `trying a station again reads its timetable now, even while the map shares the read`() = runTest {
        val backend = backend()
        val pass = passJson("35_0", 10)
        var down = true
        backend.ffi.action("actions:getStopTimetable") { if (down) throw ClientException.ServerException("down") else "[$pass]" }
        recordSubscribes(backend) { _, subscriber -> subscriber.onUpdate("[]") }
        var sheet: List<StationLine>? = null
        val sheetCollector = launch { backend.repository.stationLines(42).collect { sheet = it } }
        val mapCollector = launch { backend.repository.stationLines(42).collect {} }
        runCurrent()
        assertEquals(emptyList<StationLine>(), sheet)
        assertEquals(1, backend.ffi.calls("actions:getStopTimetable"))

        down = false
        backend.repository.retryStation(42)
        runCurrent()
        assertEquals(2, backend.ffi.calls("actions:getStopTimetable"))
        assertEquals(listOf("35_0"), sheet?.map { it.tripId })

        backend.repository.retryStation(7)
        runCurrent()
        assertEquals("another station's retry leaves this one alone", 2, backend.ffi.calls("actions:getStopTimetable"))
        sheetCollector.cancel()
        mapCollector.cancel()
    }

    private fun passJson(trip: String, inMinutes: Int): String {
        val (routeId, directionId) = trip.split("_")
        return """{"routeId":$routeId.0,"routeShortName":"$routeId","routeType":3.0,"tripId":"$trip","directionId":$directionId.0,""" +
            """"headsign":"Zorilor","at":${System.currentTimeMillis() + inMinutes * 60_000}.0}"""
    }

    @Test
    fun `station lines fill in the day's timetable and lead with starred lines`() = runTest {
        val backend = backend()
        val soon = System.currentTimeMillis()
        backend.ffi.action("actions:getStopTimetable") { "[${passJson("35_0", 10)},${passJson("9_0", 5)}]" }
        backend.dayTimetable = {
            listOf(StopDayLine("35", 3, directionId = 0, headsign = "Zorilor", passes = listOf(10, 25, 40).map { soon + it * 60_000.0 }))
        }
        backend.starredRouteIds.value = setOf(35)
        recordSubscribes(backend) { _, subscriber -> subscriber.onUpdate("[]") }
        var received: List<StationLine>? = null
        val collector = launch { backend.repository.stationLines(42).collect { received = it } }
        runCurrent()
        assertEquals(listOf("35_0", "9_0"), received?.map { it.tripId })
        assertEquals(listOf(25L, 40L).map { soon + it * 60_000 }, received?.first()?.later?.map { it.at.toEpochMilli() })
        collector.cancel()
    }

    @Test
    fun `a station whose day timetable can't be read keeps each line's next pass`() = runTest {
        val backend = backend()
        backend.ffi.action("actions:getStopTimetable") { "[${passJson("35_0", 10)}]" }
        backend.dayTimetable = { throw IllegalStateException("HTTP 503") }
        recordSubscribes(backend) { _, subscriber -> subscriber.onUpdate("[]") }
        var received: List<StationLine>? = null
        val collector = launch { backend.repository.stationLines(42).collect { received = it } }
        runCurrent()
        assertEquals(listOf("35_0"), received?.map { it.tripId })
        assertEquals(1, backend.reported("stop.dayTimetable").size)
        collector.cancel()
    }

    @Test
    fun `a day timetable that can't be reached reports only from the third time in a row`() = runTest {
        val backend = backend()
        backend.ffi.action("actions:getStopTimetable") { "[${passJson("35_0", 10)}]" }
        backend.dayTimetable = { throw java.io.IOException("offline") }
        recordSubscribes(backend) { _, subscriber -> subscriber.onUpdate("[]") }
        val collector = launch { backend.repository.stationLines(42).collect {} }
        runCurrent()
        assertTrue(backend.reported("stop.dayTimetable").isEmpty())

        repeat(2) {
            backend.repository.retryStation(42)
            runCurrent()
        }
        assertEquals(1, backend.reported("stop.dayTimetable").size)
        collector.cancel()
    }

    @Test
    fun `a day timetable that can't be reached offline is never reported, even the third time`() = runTest {
        val backend = backend()
        backend.network.value = false
        backend.ffi.action("actions:getStopTimetable") { "[${passJson("35_0", 10)}]" }
        backend.dayTimetable = { throw java.io.IOException("offline") }
        recordSubscribes(backend) { _, subscriber -> subscriber.onUpdate("[]") }
        val collector = launch { backend.repository.stationLines(42).collect {} }
        runCurrent()
        repeat(2) {
            backend.repository.retryStation(42)
            runCurrent()
        }
        assertTrue(backend.reported("stop.dayTimetable").isEmpty())
        collector.cancel()
    }

    @Test
    fun `a station shown again merges its live buses with the timetable it last read`() = runTest {
        val backend = backend()
        var timetableUp = true
        backend.ffi.action("actions:getStopTimetable") {
            if (!timetableUp) throw ClientException.ServerException("down")
            "[${passJson("35_0", 10)}]"
        }
        val arrival = """{"vehicleId":"v1","routeId":1.0,"routeShortName":"1","routeType":3.0,"tripId":"1_0","headsign":"H",""" +
            """"etaMinutes":4.0,"stopsAway":2.0,"positionAt":${System.currentTimeMillis()}.0}"""
        recordSubscribes(backend) { _, subscriber -> subscriber.onUpdate("[$arrival]") }
        val first = launch { backend.repository.stationLines(42).collect {} }
        runCurrent()
        first.cancel()
        runCurrent()

        timetableUp = false
        val seen = mutableListOf<List<String>?>()
        val again = launch { backend.repository.stationLines(42).collect { seen += it?.map { line -> line.tripId }?.sorted() } }
        runCurrent()
        assertEquals(listOf(null, listOf("1_0", "35_0")), seen)
        again.cancel()
    }

    @Test
    fun `a station's bus ids share its lines' subscription and wait for its first answer`() = runTest {
        val backend = backend()
        var subscriber: QuerySubscriber? = null
        val at = recordSubscribes(backend) { _, it -> subscriber = it }
        var ids: Set<String>? = setOf("unset")
        val lines = launch { backend.repository.stationLines(42).collect {} }
        val vehicles = launch { backend.repository.stationVehicleIds(42).collect { ids = it } }
        runCurrent()
        assertEquals(null, ids)
        assertEquals(1, at.size)

        val arrival = """{"vehicleId":"v1","routeId":1.0,"routeShortName":"1","routeType":3.0,"tripId":"1_0","headsign":"H",""" +
            """"etaMinutes":4.0,"stopsAway":2.0,"positionAt":${System.currentTimeMillis()}.0}"""
        subscriber?.onUpdate("[$arrival]")
        runCurrent()
        assertEquals(setOf("v1"), ids)

        lines.cancel()
        vehicles.cancel()
        runCurrent()
        assertEquals(0, backend.ffi.openSubscriptions)

        // reopened, it waits for a fresh answer instead of showing the last list
        val reopened = launch { backend.repository.stationVehicleIds(42).collect { ids = it } }
        runCurrent()
        assertEquals(null, ids)
        assertEquals(2, at.size)
        reopened.cancel()
    }

    @Test
    fun `a line the day's timetable lacks is read again once its pass goes by, the rest every quarter hour`() = runTest {
        val backend = backend()
        val soon = System.currentTimeMillis()
        backend.ffi.action("actions:getStopTimetable") { "[${passJson("35_0", 2)},${passJson("9_0", 5)}]" }
        backend.dayTimetable = {
            listOf(StopDayLine("35", 3, directionId = 0, headsign = "Zorilor", passes = listOf(soon + 2 * 60_000.0)))
        }
        recordSubscribes(backend) { _, subscriber -> subscriber.onUpdate("[]") }
        val lacking = launch { backend.repository.stationLines(42).collect {} }
        runCurrent()
        advanceTimeBy(330_000)
        assertEquals(1, backend.ffi.calls("actions:getStopTimetable"))
        advanceTimeBy(60_000)
        assertEquals(2, backend.ffi.calls("actions:getStopTimetable"))
        lacking.cancel()

        backend.dayTimetable = {
            listOf("35" to 0, "9" to 0).map { (line, direction) ->
                StopDayLine(line, 3, directionId = direction, headsign = "Zorilor", passes = listOf(soon + 2 * 60_000.0))
            }
        }
        val complete = launch { backend.repository.stationLines(42).collect {} }
        runCurrent()
        advanceTimeBy(14 * 60_000L)
        assertEquals(3, backend.ffi.calls("actions:getStopTimetable"))
        advanceTimeBy(60_001)
        assertEquals(4, backend.ffi.calls("actions:getStopTimetable"))
        complete.cancel()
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
