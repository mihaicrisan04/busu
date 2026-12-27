package com.mihaicrisan.busucluj.data

import com.mihaicrisan.busucluj.data.convex.ConvexConnection
import com.mihaicrisan.busucluj.data.convex.ConvexService
import com.mihaicrisan.busucluj.data.convex.HeartbeatHolder
import dev.convex.android.WebSocketState
import dev.convex.android.WebSocketState.CONNECTED
import dev.convex.android.WebSocketState.CONNECTING
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent

/** The app's connection over scripted clients. Stuck attempts are rescued only while it [isOnline]. */
@OptIn(ExperimentalCoroutinesApi::class)
class FakePhone(
    private val test: TestScope,
    isOnline: Flow<Boolean> = flowOf(false),
    private val setUp: FakeFfi.(index: Int) -> Unit = {},
) {
    /** Every client the app opened, oldest first. */
    val clients = mutableListOf<FakeFfi>()
    private val scope = test.backgroundScope
    private val connection = ConvexConnection(scope, now = { test.currentTime }, open = {
        linkOver(FakeFfi().also { it.setUp(clients.size); clients += it }, now = { test.currentTime })
    })
    val convex = ConvexService(isOnline, scope, connection)

    val open get() = clients.filter { it.closed == 0 }

    fun open(holder: HeartbeatHolder = HeartbeatHolder.APP) = convex.startHeartbeat(holder).also { test.runCurrent() }

    fun leave(holder: HeartbeatHolder = HeartbeatHolder.APP) = convex.stopHeartbeat(holder).also { test.runCurrent() }

    fun socket(state: WebSocketState, client: FakeFfi = clients.last()) = client.pushSocket(state).also { test.runCurrent() }

    /** Opened, connected, then away long enough for Android to cut the connection. */
    fun awayAndCutOff() {
        open()
        socket(CONNECTED)
        leave()
        test.advanceTimeBy(10_000)
        socket(CONNECTING)
    }
}

fun vehiclesJson(vararg ids: String) =
    ids.joinToString(",", "[", "]") { """{"_id":"$it","latitude":46.77,"longitude":23.59,"routeId":1.0,"routeShortName":"1","routeType":3.0}""" }
