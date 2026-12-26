package com.mihaicrisan.busucluj.data.convex

import android.os.SystemClock
import com.mihaicrisan.busucluj.BuildConfig
import dev.convex.android.ConvexClient
import dev.convex.android.MobileConvexClient
import dev.convex.android.MobileConvexClientInterface
import dev.convex.android.WebSocketState
import dev.convex.android.WebSocketStateSubscriber
import kotlin.random.Random
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * How long a client gets to connect for the first time before a return may replace it. The SDK
 * puts no limit on an attempt, and at a 2.6 s round trip DNS, TCP, TLS and the websocket take 10 s.
 */
private const val FIRST_CONNECT_MS = 15_000L

/**
 * How long an attempt may go without connecting or failing before it counts as stuck: twice as long
 * each round, up to 32 s, and stretched at random so phones that lose the server together spread out.
 */
private fun patience(round: Int): Long = ((8_000L shl round.coerceAtMost(2)) * Random.nextDouble(1.0, 1.5)).toLong()

/** The longest the SDK rests before its [attempt]th try in a row: two random waits, each up to 100 ms and doubling up to 15 s. */
private fun longestRest(attempt: Int): Long = 2 * (100L shl (attempt - 1).coerceIn(0, 8)).coerceAtMost(15_000L)

/** The SDK drops a connection that is silent for 30 s, so one that lasted longer had answered, and that starts its waits over. */
private const val ANSWERED_AFTER_MS = 35_000L

/** One SDK client. It connects on its first call and, dropped, waits longer after every failed attempt, up to 15 s. */
class ConvexLink(
    native: (url: String, clientId: String, socket: WebSocketStateSubscriber) -> MobileConvexClientInterface,
    private val now: () -> Long = SystemClock::elapsedRealtime,
    val close: () -> Unit,
) {
    val calls = MutableStateFlow(0)
    @Volatile var firstCallAt: Long? = null
    @Volatile var hasConnected = false

    /** Which try in a row to connect this is: 0 before the first call, null while connected. */
    val attempt = MutableStateFlow<Int?>(0)

    val client = ConvexClient(BuildConfig.CONVEX_URL, { url, id, socket -> native(url, id, AttemptCounter(socket)) })

    /** Whether it connects; false once an attempt has been stuck for [patience]. */
    @OptIn(ExperimentalCoroutinesApi::class)
    suspend fun connects(patience: Long): Boolean = attempt.mapLatest { attempt ->
        if (attempt != null) delay(longestRest(attempt) + patience)
        attempt == null
    }.first()

    /** The SDK reports CONNECTING again after every failed attempt, which its own state flow doesn't show. */
    private inner class AttemptCounter(private val socket: WebSocketStateSubscriber?) : WebSocketStateSubscriber {
        private var attempts = 0
        private var connectedAt: Long? = null

        override fun onStateChange(state: WebSocketState) {
            socket?.onStateChange(state)
            if (state == WebSocketState.CONNECTED) {
                connectedAt = now()
                attempt.value = null
            } else {
                if (connectedAt?.let { now() - it > ANSWERED_AFTER_MS } == true) attempts = 0
                connectedAt = null
                attempt.value = ++attempts
            }
        }
    }

    companion object {
        /** The SDK keeps its native half to itself, and only that can be closed. */
        fun open(): ConvexLink {
            lateinit var native: MobileConvexClient
            return ConvexLink({ url, id, socket -> MobileConvexClient(url, id, socket).also { native = it } }, close = { native.close() })
        }
    }
}

/**
 * The app's connection to Convex. Android cuts a backgrounded app off the network, so a returning
 * rider can find the SDK in one of its long waits, which nothing can cut short. A fresh client
 * connects at once: [reconnectIfDown] swaps it in, and every call still open moves to it.
 * An attempt the server never answers hangs for good, which is what [rescueWhenStuck] is for.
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
        retire(link)
    }

    /**
     * Runs while someone needs live data. An attempt that is stuck gets company: a fresh client tries
     * next to it, renewed whenever it gets stuck too, and the first to connect stays. Attempts that
     * fail are left to the SDK, which tries again by itself, so a server that is down sees no more of them.
     */
    suspend fun rescueWhenStuck(isOnline: Flow<Boolean>) = combine(current, isOnline, ::Pair).collectLatest { (link, online) ->
        if (!online) return@collectLatest
        var round = 0 // kept while the link's own attempts fail, so a server that takes long to say no sees longer gaps too
        link.attempt.collectLatest { attempt ->
            if (attempt == null) round = 0
            if (attempt == null || attempt == 0) return@collectLatest
            delay(longestRest(attempt) + patience(round))
            while (!connectInsteadOf(link, patience(round))) round++
        }
    }

    /** False when the fresh client got stuck as well, or the phone had no threads or files left to make one. */
    private suspend fun connectInsteadOf(stuck: ConvexLink, patience: Long): Boolean {
        val spare = runCatching(open).getOrElse {
            delay(patience)
            return false
        }
        var isUsed = false
        try {
            return coroutineScope {
                // it connects on its first call, and this one is safe to repeat
                val firstCall = launch { runCatching { spare.client.mutation<String?>("activity:heartbeat") } }
                spare.connects(patience).also { connected ->
                    firstCall.cancel()
                    if (connected) isUsed = replace(stuck, spare)
                }
            }
        } finally {
            if (!isUsed) retire(spare)
        }
    }

    /** False when [stuck] connected after all or a return replaced it first. */
    @Synchronized
    private fun replace(stuck: ConvexLink, spare: ConvexLink): Boolean {
        if (current.value !== stuck || stuck.attempt.value == null) return false
        spare.firstCallAt = now()
        spare.hasConnected = true
        current.value = spare
        retire(stuck)
        return true
    }

    private fun retire(link: ConvexLink) {
        scope.launch {
            // closing waits for the client's threads, so it's done here and not by whichever call lets go last
            link.calls.first { it == 0 }
            link.close()
        }
    }
}
