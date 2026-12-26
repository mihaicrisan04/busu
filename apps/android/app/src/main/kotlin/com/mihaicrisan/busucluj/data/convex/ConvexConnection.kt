package com.mihaicrisan.busucluj.data.convex

import android.os.SystemClock
import com.mihaicrisan.busucluj.BuildConfig
import dev.convex.android.ConvexClient
import dev.convex.android.MobileConvexClient
import dev.convex.android.WebSocketState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * How long a client gets to connect for the first time before a return may replace it. The SDK
 * puts no limit on an attempt, and at a 2.6 s round trip DNS, TCP, TLS and the websocket take 10 s.
 */
private const val FIRST_CONNECT_MS = 15_000L

/** One SDK client. It connects on its first call and, dropped, waits longer after every failed attempt, up to 15 s. */
class ConvexLink(val client: ConvexClient, val close: () -> Unit) {
    val calls = MutableStateFlow(0)
    @Volatile var firstCallAt: Long? = null
    @Volatile var hasConnected = false

    companion object {
        /** The SDK keeps its native half to itself, and only that can be closed. */
        fun open(): ConvexLink {
            lateinit var native: MobileConvexClient
            val client = ConvexClient(BuildConfig.CONVEX_URL, { url, id, socket -> MobileConvexClient(url, id, socket).also { native = it } })
            return ConvexLink(client, native::close)
        }
    }
}

/**
 * The app's connection to Convex. Android cuts a backgrounded app off the network, so a returning
 * rider can find the SDK in one of its long waits, which nothing can cut short. A fresh client
 * connects at once: [reconnectIfDown] swaps it in, and every call still open moves to it.
 */
class ConvexConnection(
    private val scope: CoroutineScope,
    private val now: () -> Long = SystemClock::elapsedRealtime,
    private val open: () -> ConvexLink = ConvexLink::open,
) {
    private val current = MutableStateFlow(open())

    init {
        scope.launch {
            current.collectLatest { link ->
                link.client.webSocketStateFlow.first { it == WebSocketState.CONNECTED }
                link.hasConnected = true
            }
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    val state: Flow<WebSocketState> = current.flatMapLatest { it.client.webSocketStateFlow }.distinctUntilChanged()

    /** [calls] on the current client, dropped there and started over on each new one. */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun <T> stream(calls: (ConvexClient) -> Flow<T>): Flow<T> = current.flatMapLatest { link ->
        flow {
            link.calls.update { it + 1 }
            try {
                // the client may have been swapped and closed before this call got here; counted
                // first, so one that passes can't be closed under it
                if (current.value !== link) awaitCancellation()
                if (link.firstCallAt == null) link.firstCallAt = now()
                emitAll(calls(link.client))
            } finally {
                link.calls.update { it - 1 }
            }
        }
    }

    /** Only for a [call] that is safe to repeat: one already sent when the client is swapped is sent again. */
    suspend fun <T> repeatable(call: suspend (ConvexClient) -> T): T = stream { client -> flow { emit(call(client)) } }.first()

    /** A client still connecting for the first time is left alone, so returning often on a slow network can't keep it from getting there. */
    @Synchronized
    fun reconnectIfDown() {
        val link = current.value
        val firstCallAt = link.firstCallAt ?: return
        if (link.client.webSocketStateFlow.value == WebSocketState.CONNECTED) return
        if (!link.hasConnected && now() - firstCallAt < FIRST_CONNECT_MS) return
        current.value = open()
        scope.launch {
            // closing waits for the client's threads, so it's done here and not by whichever call lets go last
            link.calls.first { it == 0 }
            link.close()
        }
    }
}
