package com.mihaicrisan.busucluj.telemetry

import com.mihaicrisan.busucluj.data.FakeFfi
import com.mihaicrisan.busucluj.data.convex.ReadTimeoutException
import com.mihaicrisan.busucluj.data.convexOver
import com.mihaicrisan.busucluj.data.droppedChannel
import com.mihaicrisan.busucluj.data.lostInFlight
import dev.convex.android.ClientException
import dev.convex.android.ConvexError
import dev.convex.android.ServerError
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.SerializationException
import org.junit.Assert.assertEquals
import org.junit.Test

class TelemetryReportingTest {
    private var enabled = true
    private var reachable = true
    private val captured = mutableListOf<Triple<Throwable, String, ErrorCategory>>()
    private val reporter = ErrorReporter(isEnabled = { enabled }, canReachNetwork = { reachable }) { error, context, category ->
        captured += Triple(error, context, category)
    }

    private suspend fun errorFrom(block: suspend () -> Any?): Throwable = runCatching { block() }.exceptionOrNull()!!

    @Test
    fun `a failure while reporting is off takes no slot`() {
        enabled = false
        reporter.report(ServerError("boom"), "route.bundle")
        assertEquals(0, captured.size)

        enabled = true
        reporter.report(ServerError("boom"), "route.bundle")
        assertEquals(1, captured.size)
    }

    @Test
    fun `a transport failure without a reachable network is not sent and takes no slot`() {
        reachable = false
        reporter.report(ReadTimeoutException(), "sync.routes")
        assertEquals(0, captured.size)

        reachable = true
        reporter.report(ReadTimeoutException(), "sync.routes")
        assertEquals(listOf(ErrorCategory.TRANSPORT), captured.map { it.third })
    }

    @Test
    fun `other failures are sent without a reachable network`() {
        reachable = false
        reporter.report(SerializationException("bad"), "sync.routes")
        reporter.report(ServerError("boom"), "sync.routes")
        reporter.report(IllegalStateException("disk"), "sync.routes")
        assertEquals(
            listOf(ErrorCategory.DECODE, ErrorCategory.SERVER, ErrorCategory.STORAGE),
            captured.map { it.third },
        )
    }

    @Test
    fun `the same context and category is sent once`() {
        repeat(3) { reporter.report(ServerError("boom"), "route.bundle") }
        assertEquals(1, captured.size)
    }

    @Test
    fun `a transport outage doesn't hide a later decode, server or storage failure`() {
        reporter.report(ReadTimeoutException(), "stops.fetchAll")
        reporter.report(SerializationException("bad"), "stops.fetchAll")
        reporter.report(ServerError("boom"), "stops.fetchAll")
        reporter.report(IllegalStateException("disk"), "stops.fetchAll")
        assertEquals(
            listOf(ErrorCategory.TRANSPORT, ErrorCategory.DECODE, ErrorCategory.SERVER, ErrorCategory.STORAGE),
            captured.map { it.third },
        )
    }

    @Test
    fun `cancellation is never reported`() {
        reporter.report(CancellationException("left the screen"), "route.bundle")
        assertEquals(0, captured.size)
    }

    @Test
    fun `an action that lost its channel is transport`() = runTest {
        val ffi = FakeFfi().apply { action("actions:getAllStops") { throw droppedChannel } }
        val error = errorFrom { convexOver(ffi).getAllStops() }
        assertEquals(ErrorCategory.TRANSPORT, errorCategory(error))
    }

    @Test
    fun `an action lost in flight is transport, though the SDK calls it a ServerError`() = runTest {
        val ffi = FakeFfi().apply { action("actions:getAllStops") { throw lostInFlight } }
        val error = errorFrom { convexOver(ffi).getAllStops() }
        assertEquals(ErrorCategory.TRANSPORT, errorCategory(error))
    }

    @Test
    fun `an action reply that can't be decoded is decode, though the SDK calls it an InternalError`() = runTest {
        val ffi = FakeFfi().apply { action("actions:getAllStops") { "{}" } }
        val error = errorFrom { convexOver(ffi).getAllStops() }
        assertEquals(ErrorCategory.DECODE, errorCategory(error))
    }

    @Test
    fun `a subscription that can't be set up is transport`() = runTest {
        val ffi = FakeFfi().apply { onSubscribe = { _, _, _ -> throw droppedChannel } }
        val error = errorFrom { convexOver(ffi).liveVehicles().first() }
        assertEquals(ErrorCategory.TRANSPORT, errorCategory(error))
    }

    @Test
    fun `a subscription update that can't be decoded is decode`() = runTest {
        val ffi = FakeFfi().apply { onSubscribe = { _, _, subscriber -> subscriber.onUpdate("{}") } }
        val error = errorFrom { convexOver(ffi).liveVehicles().first() }
        assertEquals(ErrorCategory.DECODE, errorCategory(error))
    }

    @Test
    fun `remaining shapes are classified`() {
        assertEquals(ErrorCategory.TRANSPORT, errorCategory(ReadTimeoutException()))
        assertEquals(ErrorCategory.TRANSPORT, errorCategory(IOException("reset")))
        assertEquals(ErrorCategory.SERVER, errorCategory(ServerError("boom")))
        assertEquals(ErrorCategory.SERVER, errorCategory(ConvexError("nope", "{}")))
        assertEquals(ErrorCategory.SERVER, errorCategory(ClientException.ServerException("boom")))
        assertEquals(ErrorCategory.STORAGE, errorCategory(IllegalStateException("disk")))
    }
}
