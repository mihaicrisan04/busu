package com.mihaicrisan.busucluj.data

import com.mihaicrisan.busucluj.data.convex.ConvexConnection
import com.mihaicrisan.busucluj.data.convex.ConvexService
import com.mihaicrisan.busucluj.data.convex.HeartbeatHolder
import dev.convex.android.InternalError
import dev.convex.android.QuerySubscriber
import dev.convex.android.WebSocketState
import dev.convex.android.WebSocketState.CONNECTED
import dev.convex.android.WebSocketState.CONNECTING
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Coming back to the app while its connection is down. */
@OptIn(ExperimentalCoroutinesApi::class)
class ConvexReconnectTest {
    private val stops = "actions:getAllStops"

    /** Every client the app opened, oldest first. */
    private inner class Phone(private val test: TestScope, private val setUp: FakeFfi.(index: Int) -> Unit = {}) {
        val clients = mutableListOf<FakeFfi>()
        private val scope = test.backgroundScope
        val convex = ConvexService(
            scope,
            ConvexConnection(scope, now = { test.currentTime }, open = { linkOver(FakeFfi().also { it.setUp(clients.size); clients += it }) }),
        )

        fun open() = convex.startHeartbeat(HeartbeatHolder.APP).also { test.runCurrent() }

        fun leave() = convex.stopHeartbeat(HeartbeatHolder.APP).also { test.runCurrent() }

        fun socket(state: WebSocketState) = clients.last().pushSocket(state).also { test.runCurrent() }

        /** Opened, connected, then away long enough for Android to cut the connection. */
        fun awayAndCutOff() {
            open()
            socket(CONNECTED)
            leave()
            test.advanceTimeBy(10_000)
            socket(CONNECTING)
        }
    }

    private fun vehicles(vararg ids: String) =
        ids.joinToString(",", "[", "]") { """{"_id":"$it","latitude":46.77,"longitude":23.59,"routeId":1.0,"routeShortName":"1","routeType":3.0}""" }

    @Test
    fun `coming back while cut off connects on a fresh client and closes the old one`() = runTest {
        val phone = Phone(this).apply { awayAndCutOff() }
        phone.open()
        assertEquals(2, phone.clients.size)
        assertEquals(listOf(1, 0), phone.clients.map { it.closed })
        assertEquals("the new client gets the heartbeat", 1, phone.clients[1].mutations)
    }

    @Test
    fun `coming back while still connected keeps the client`() = runTest {
        val phone = Phone(this).apply { open() }
        phone.socket(CONNECTED)
        phone.leave()
        advanceTimeBy(60_000)
        phone.open()
        assertEquals(1, phone.clients.size)
        assertEquals(0, phone.clients[0].closed)
    }

    @Test
    fun `every open subscription moves over once, and the old client's late updates go nowhere`() = runTest {
        val subscribers = mutableListOf<List<Pair<String, QuerySubscriber>>>()
        val phone = Phone(this) {
            val mine = mutableListOf<Pair<String, QuerySubscriber>>().also { subscribers += it }
            onSubscribe = { name, _, subscriber -> mine += name to subscriber }
        }
        val buses = mutableListOf<List<String>>()
        backgroundScope.launch { phone.convex.liveVehicles().collect { result -> buses += result.getOrThrow().map { it.id } } }
        backgroundScope.launch { phone.convex.stopArrivals(1).collect {} }
        backgroundScope.launch { phone.convex.stopArrivals(2).collect {} }
        backgroundScope.launch { phone.convex.busStopEtas("v1").collect {} }
        phone.awayAndCutOff()
        subscribers[0].first { it.first == "queries:liveVehicles" }.second.onUpdate(vehicles("a"))
        runCurrent()

        phone.open()
        assertEquals(0, phone.clients[0].openSubscriptions)
        assertEquals(
            listOf("queries:busStopEtas", "queries:liveVehicles", "queries:stopArrivals", "queries:stopArrivals"),
            subscribers[1].map { it.first }.sorted(),
        )
        assertEquals(4, phone.clients[1].openSubscriptions)

        subscribers[0].first { it.first == "queries:liveVehicles" }.second.onUpdate(vehicles("late"))
        subscribers[1].first { it.first == "queries:liveVehicles" }.second.onUpdate(vehicles("b"))
        runCurrent()
        assertEquals(listOf(listOf("a"), listOf("b")), buses)
    }

    @Test
    fun `an update that can't be decoded still fails the stream after a move`() = runTest {
        val phone = Phone(this) { index -> if (index == 1) onSubscribe = { _, _, subscriber -> subscriber.onUpdate("{}") } }
        val failure = async { runCatching { phone.convex.liveVehicles().collect {} }.exceptionOrNull() }
        phone.awayAndCutOff()
        phone.open()
        assertTrue(failure.await() is InternalError)
    }

    @Test
    fun `a read waiting on the old client is asked again on the new one and answers once`() = runTest {
        val phone = Phone(this) { index -> action(stops) { if (index == 0) awaitCancellation() else "[${stopJson(7)}]" } }
        phone.awayAndCutOff()
        val read = async { phone.convex.getAllStops() }
        runCurrent()
        phone.open()
        assertEquals(listOf(7), read.await().map { it.stopId })
        assertEquals(listOf(1, 1), phone.clients.map { it.calls(stops) })
        assertEquals("nothing holds the old client open", 1, phone.clients[0].closed)
    }

    @Test
    fun `an old client closes only once its last call has let go`() = runTest {
        val phone = Phone(this) { index ->
            if (index == 0) action(stops) { try { awaitCancellation() } finally { withContext(NonCancellable) { delay(1_000) } } }
        }
        phone.awayAndCutOff()
        val read = async { phone.convex.getAllStops() }
        runCurrent()
        phone.open()
        advanceTimeBy(1_000)
        assertEquals(0, phone.clients[0].closed)
        runCurrent()
        assertEquals(1, phone.clients[0].closed)
        read.await()
    }

    @Test
    fun `a live watch's pending heartbeat moves with the app's return`() = runTest {
        val phone = Phone(this) { index -> if (index == 0) onMutation = { if (mutations > 1) awaitCancellation() } }
        phone.convex.startHeartbeat(HeartbeatHolder.LIVE_WATCH)
        runCurrent()
        phone.awayAndCutOff()
        advanceTimeBy(60_000)
        assertEquals(2, phone.clients[0].mutations)
        phone.open()
        assertEquals(1, phone.clients[1].mutations)
        assertEquals(1, phone.clients[0].closed)
        advanceTimeBy(60_001)
        assertEquals(2, phone.clients[1].mutations)
    }

    @Test
    fun `returns more than 5 s apart let a slow first connect finish`() = runTest {
        val phone = Phone(this).apply { awayAndCutOff() }
        phone.open()
        repeat(2) {
            phone.leave()
            advanceTimeBy(6_000)
            phone.open()
        }
        assertEquals("12 s into its first connect", 2, phone.clients.size)
        phone.socket(CONNECTED)
        phone.leave()
        phone.open()
        assertEquals(listOf(1, 0), phone.clients.map { it.closed })
    }

    @Test
    fun `a client that had connected is replaced however young it is`() = runTest {
        val phone = Phone(this).apply { open() }
        phone.socket(CONNECTED)
        phone.leave()
        advanceTimeBy(6_000)
        phone.socket(CONNECTING)
        phone.open()
        assertEquals(2, phone.clients.size)
    }

    @Test
    fun `a call that reaches a client after it was swapped out and closed goes to the next one`() = runTest {
        val phone = Phone(this) { index ->
            action(stops) {
                if (index > 0) return@action "[]"
                try { awaitCancellation() } finally { withContext(NonCancellable) { delay(1_000) } }
            }
        }
        phone.awayAndCutOff()
        val read = async { phone.convex.getAllStops() }
        runCurrent()
        phone.open() // the read is still letting go of the first client when the second comes and goes
        phone.socket(CONNECTED)
        phone.socket(CONNECTING)
        phone.leave()
        phone.open()
        assertEquals(listOf(0, 1, 0), phone.clients.map { it.closed })
        read.await()
        assertEquals(listOf(1, 0, 1), phone.clients.map { it.calls(stops) })
    }

    @Test
    fun `coming back offline, then again once the network is there, connects at once both times`() = runTest {
        val phone = Phone(this).apply { awayAndCutOff() }
        phone.open()
        phone.leave()
        advanceTimeBy(30_000)
        phone.open()
        assertEquals(listOf(1, 1, 0), phone.clients.map { it.closed })
    }

    @Test
    fun `a client nobody has called yet is kept`() = runTest {
        val phone = Phone(this)
        advanceTimeBy(60_000)
        phone.open()
        assertEquals(1, phone.clients.size)
    }

    @Test
    fun `without a return, a dropped connection is left to the SDK`() = runTest {
        val phone = Phone(this).apply { open() }
        phone.socket(CONNECTED)
        phone.socket(CONNECTING)
        advanceTimeBy(120_000)
        assertEquals(1, phone.clients.size)
    }

    @Test
    fun `the socket state follows the client in use`() = runTest {
        val phone = Phone(this)
        val states = mutableListOf<WebSocketState>()
        backgroundScope.launch { phone.convex.webSocketState.toList(states) }
        phone.awayAndCutOff()
        phone.open()
        phone.clients[0].pushSocket(CONNECTED)
        runCurrent()
        assertEquals(listOf(CONNECTING, CONNECTED, CONNECTING), states)
        phone.socket(CONNECTED)
        assertEquals(CONNECTED, states.last())
    }

    @Test
    fun `fifty returns close fifty clients`() = runTest {
        val phone = Phone(this)
        backgroundScope.launch { phone.convex.liveVehicles().collect {} }
        repeat(50) { phone.awayAndCutOff() }
        phone.open()
        assertEquals(51, phone.clients.size)
        assertEquals(List(50) { 1 } + 0, phone.clients.map { it.closed })
        assertEquals(List(50) { 0 } + 1, phone.clients.map { it.openSubscriptions })
    }
}
