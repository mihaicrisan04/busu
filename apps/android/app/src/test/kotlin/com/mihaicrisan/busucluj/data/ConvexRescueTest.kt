package com.mihaicrisan.busucluj.data

import com.mihaicrisan.busucluj.data.convex.ConvexConnection
import com.mihaicrisan.busucluj.data.convex.ConvexService
import com.mihaicrisan.busucluj.data.convex.HeartbeatHolder
import dev.convex.android.QuerySubscriber
import dev.convex.android.WebSocketState.CONNECTED
import dev.convex.android.WebSocketState.CONNECTING
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** An attempt to connect that hangs: the SDK would wait for it forever. */
@OptIn(ExperimentalCoroutinesApi::class)
class ConvexRescueTest {
    private fun TestScope.onlinePhone(setUp: FakeFfi.(index: Int) -> Unit = {}) = FakePhone(this, flowOf(true), setUp)

    /** Just past the longest first wait, 200 ms of rest and 12 s of patience, before a second one can end. */
    private val firstRescue = 12_201L

    @Test
    fun `a stuck first attempt gets company, and the first to connect stays`() = runTest {
        val phone = onlinePhone().apply { open() }
        advanceTimeBy(7_999)
        assertEquals("still a slow attempt", 1, phone.clients.size)
        advanceTimeBy(firstRescue - 7_999)
        assertEquals(listOf(0, 0), phone.clients.map { it.closed })
        phone.socket(CONNECTED)
        assertEquals(listOf(1, 0), phone.clients.map { it.closed })
        advanceTimeBy(600_000)
        assertEquals("connected, it is left alone", 2, phone.clients.size)
    }

    @Test
    fun `a healthy launch and hours connected open one client`() = runTest {
        val phone = onlinePhone().apply { open() }
        phone.socket(CONNECTED)
        advanceTimeBy(7_200_000)
        assertEquals(1, phone.clients.size)
    }

    @Test
    fun `connected counts, not answered`() = runTest {
        val phone = onlinePhone { onMutation = { awaitCancellation() } }
        backgroundScope.launch { phone.convex.liveVehicles().collect {} }
        phone.open()
        phone.socket(CONNECTED)
        advanceTimeBy(600_000)
        assertEquals(1, phone.clients.size)
    }

    @Test
    fun `a slow attempt that connects first keeps its place and the other one closes`() = runTest {
        val phone = onlinePhone().apply { open() }
        advanceTimeBy(firstRescue)
        phone.socket(CONNECTED, phone.clients[0])
        assertEquals(listOf(0, 1), phone.clients.map { it.closed })
        advanceTimeBy(600_000)
        assertEquals(2, phone.clients.size)
    }

    @Test
    fun `both connecting at the same moment leave one, and it is connected`() = runTest {
        val phone = onlinePhone().apply { open() }
        advanceTimeBy(firstRescue)
        phone.clients[1].pushSocket(CONNECTED)
        phone.clients[0].pushSocket(CONNECTED)
        runCurrent()
        assertEquals(listOf(0, 1), phone.clients.map { it.closed })
    }

    @Test
    fun `a server that fails every attempt sees no extra client, even at the SDK's longest waits`() = runTest {
        val phone = onlinePhone().apply { open() }
        repeat(40) { failures ->
            phone.socket(CONNECTING)
            advanceTimeBy(2 * (100L shl failures.coerceAtMost(8)).coerceAtMost(15_000))
        }
        assertEquals(1, phone.clients.size)
    }

    @Test
    fun `connections dropped before they answer don't start the count over`() = runTest {
        val phone = onlinePhone().apply { open() }
        repeat(20) { failures ->
            phone.socket(CONNECTED)
            phone.socket(CONNECTING)
            advanceTimeBy(2 * (100L shl failures.coerceAtMost(8)).coerceAtMost(15_000))
        }
        assertEquals(1, phone.clients.size)
    }

    @Test
    fun `against a silent server the attempts thin out and never pile up`() = runTest {
        val phone = onlinePhone().apply { open() }
        var mostOpen = 0
        repeat(60) {
            advanceTimeBy(1_000)
            mostOpen = maxOf(mostOpen, phone.open.size)
        }
        assertEquals("in the first minute", 4, phone.clients.size)
        val before = phone.clients.size
        advanceTimeBy(600_000)
        val perTenMinutes = phone.clients.size - before
        assertTrue("$perTenMinutes in ten minutes", perTenMinutes in 12..19)
        assertEquals("the first and its company", 2, mostOpen)
        assertEquals(2, phone.open.size)
    }

    @Test
    fun `company the server turns away retries by itself instead of being renewed`() = runTest {
        val phone = onlinePhone().apply { open() }
        advanceTimeBy(firstRescue)
        repeat(30) { failures ->
            phone.socket(CONNECTING)
            advanceTimeBy(2 * (100L shl failures.coerceAtMost(8)).coerceAtMost(15_000))
        }
        assertEquals(2, phone.clients.size)
    }

    @Test
    fun `a dropped connection whose next attempt hangs is rescued too`() = runTest {
        val phone = onlinePhone().apply { open() }
        phone.socket(CONNECTED)
        advanceTimeBy(60_000)
        phone.socket(CONNECTING)
        advanceTimeBy(firstRescue + 200)
        phone.socket(CONNECTED)
        assertEquals(listOf(1, 0), phone.clients.map { it.closed })
    }

    @Test
    fun `no company without a validated network, and what was open closes when it goes`() = runTest {
        val online = MutableStateFlow(false)
        val phone = FakePhone(this, online).apply { open() }
        advanceTimeBy(600_000)
        assertEquals(1, phone.clients.size)
        online.value = true
        advanceTimeBy(firstRescue)
        assertEquals(2, phone.clients.size)
        online.value = false
        advanceTimeBy(600_000)
        assertEquals(listOf(0, 1), phone.clients.map { it.closed })
    }

    @Test
    fun `no company in the background, unless a live watch needs it`() = runTest {
        val phone = onlinePhone().apply { open() }
        advanceTimeBy(firstRescue)
        phone.leave()
        assertEquals(listOf(0, 1), phone.clients.map { it.closed })
        advanceTimeBy(600_000)
        assertEquals(2, phone.clients.size)
        phone.open(HeartbeatHolder.LIVE_WATCH)
        assertEquals("a client stuck that long is replaced at once", listOf(1, 1, 0), phone.clients.map { it.closed })
        advanceTimeBy(firstRescue)
        assertEquals(4, phone.clients.size)
    }

    @Test
    fun `a return while a live watch's client is being rescued leaves one client`() = runTest {
        val phone = onlinePhone().apply { open(HeartbeatHolder.LIVE_WATCH) }
        advanceTimeBy(15_000)
        assertEquals("company is there", 2, phone.clients.size)
        phone.open()
        assertEquals("the return replaced the stuck client and dropped its company", listOf(1, 1, 0), phone.clients.map { it.closed })
        phone.clients[1].pushSocket(CONNECTED)
        runCurrent()
        assertEquals("too late to take over", listOf(1, 1, 0), phone.clients.map { it.closed })
        phone.socket(CONNECTED)
        advanceTimeBy(600_000)
        assertEquals(3, phone.clients.size)
    }

    @Test
    fun `a return right after a rescue keeps the rescued client`() = runTest {
        val phone = onlinePhone().apply { open() }
        advanceTimeBy(firstRescue)
        phone.clients[1].pushSocket(CONNECTED)
        phone.open()
        assertEquals(1, phone.open.size)
        phone.socket(CONNECTED)
        phone.leave()
        phone.open()
        assertEquals(1, phone.open.size)
    }

    @Test
    fun `fifty rescues close fifty clients, move the subscription and keep updates in order`() = runTest {
        val subscribers = mutableListOf<QuerySubscriber>()
        val phone = onlinePhone { onSubscribe = { _, _, subscriber -> subscribers += subscriber } }
        val buses = mutableListOf<String>()
        backgroundScope.launch { phone.convex.liveVehicles().collect { result -> buses += result.getOrThrow().single().id } }
        phone.open()
        repeat(50) { round ->
            val stuck = phone.open.single()
            while (phone.open.size == 1) advanceTimeBy(100)
            phone.socket(CONNECTED)
            assertEquals(1, stuck.closed)
            subscribers.last().onUpdate(vehiclesJson("$round"))
            subscribers[subscribers.size - 2].onUpdate(vehiclesJson("late"))
            runCurrent()
            advanceTimeBy(40_000)
            phone.socket(CONNECTING)
        }
        assertEquals(List(50) { "$it" }, buses)
        assertEquals(List(50) { 1 } + 0, phone.clients.map { it.closed })
        assertEquals(List(50) { 0 } + 1, phone.clients.map { it.openSubscriptions })
    }

    @Test
    fun `a phone that can't make another client keeps the one it has and its heartbeats`() = runTest {
        val clients = mutableListOf<FakeFfi>()
        val connection = ConvexConnection(backgroundScope, now = { currentTime }, open = {
            check(clients.isEmpty()) { "no threads left" }
            linkOver(FakeFfi().also { clients += it }, now = { currentTime })
        })
        ConvexService(flowOf(true), backgroundScope, connection).startHeartbeat(HeartbeatHolder.APP)
        advanceTimeBy(200_000)
        assertEquals("one a minute", 4, clients.single().mutations)
        assertEquals(0, clients.single().closed)
    }

    @Test
    fun `gaps keep growing when the server takes a minute to refuse each attempt`() = runTest {
        val phone = onlinePhone().apply { open() }
        repeat(9) {
            advanceTimeBy(60_000)
            phone.socket(CONNECTING, phone.clients[0])
        }
        val before = phone.clients.size
        repeat(10) {
            advanceTimeBy(60_000)
            phone.socket(CONNECTING, phone.clients[0])
        }
        val inTenMinutes = phone.clients.size - before
        assertTrue("$inTenMinutes extra clients in ten minutes", inTenMinutes <= 10)
    }
}
