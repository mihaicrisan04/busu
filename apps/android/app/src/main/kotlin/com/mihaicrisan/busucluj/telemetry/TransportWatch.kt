package com.mihaicrisan.busucluj.telemetry

import android.os.SystemClock
import com.mihaicrisan.busucluj.data.NetworkInterface
import dev.convex.android.WebSocketState
import io.sentry.IScope
import kotlin.math.roundToLong
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * What the Convex socket and the network were doing when a read failed on
 * transport. A socket that never finished connecting and a half-open one both
 * end in the same read timeout; these tags tell them apart (BUSU-166).
 */
object TransportWatch {
    private val trail = MutableStateFlow(TransportTrail(launchedAtMs = SystemClock.elapsedRealtime()))

    fun watch(scope: CoroutineScope, socket: Flow<WebSocketState>, network: Flow<NetworkInterface>) {
        scope.launch { socket.collect { state -> trail.update { it.socketChanged(state, SystemClock.elapsedRealtime()) } } }
        scope.launch { network.collect { reading -> trail.update { it.networkChanged(reading, SystemClock.elapsedRealtime()) } } }
    }

    fun annotate(scope: IScope) = trail.value.annotate(scope, SystemClock.elapsedRealtime())
}

/** The socket's and the network's latest changes since launch; times are [SystemClock.elapsedRealtime]. */
data class TransportTrail(
    val launchedAtMs: Long,
    val socket: WebSocketState? = null,
    /** The client is CONNECTING from creation, before its first read, so a process a widget
     *  started keeps counting from there; `since_launch_s` shows when that's the case. */
    val socketSinceMs: Long = launchedAtMs,
    val everConnected: Boolean = false,
    val network: NetworkInterface? = null,
    val networkChangedAtMs: Long? = null,
) {
    fun socketChanged(state: WebSocketState, atMs: Long): TransportTrail =
        if (state == socket) {
            this
        } else {
            copy(socket = state, socketSinceMs = atMs, everConnected = everConnected || state == WebSocketState.CONNECTED)
        }

    /** The first reading isn't a change. */
    fun networkChanged(reading: NetworkInterface, atMs: Long): TransportTrail = copy(
        network = reading,
        networkChangedAtMs = if (network != null && network != reading) atMs else networkChangedAtMs,
    )

    fun annotate(scope: IScope, nowMs: Long) {
        tags(nowMs).forEach(scope::setTag)
        scope.setContexts("transport", details(nowMs))
    }

    fun tags(nowMs: Long): Map<String, String> = mapOf(
        "ws.state" to (socket?.name?.lowercase() ?: "unknown"),
        "ws.state_age_s" to ageBucket(nowMs - socketSinceMs),
        "ws.ever_connected" to everConnected.toString(),
        "net.interface" to (network?.name?.lowercase() ?: "unknown"),
        "net.changed_recently" to (networkChangedAtMs?.let { nowMs - it < RECENT_NETWORK_CHANGE_MS } ?: false).toString(),
    )

    /** The raw seconds behind the bucketed tags. */
    fun details(nowMs: Long): Map<String, Double> = buildMap {
        put("ws_state_age_s", tenths(nowMs - socketSinceMs))
        put("since_launch_s", tenths(nowMs - launchedAtMs))
        networkChangedAtMs?.let { put("net_changed_s_ago", tenths(nowMs - it)) }
    }

    companion object {
        const val RECENT_NETWORK_CHANGE_MS = 30_000L

        /** Few enough values to stay a useful tag. */
        fun ageBucket(ageMs: Long): String = when {
            ageMs < 5_000 -> "<5"
            ageMs < 15_000 -> "5-15"
            ageMs < 30_000 -> "15-30"
            ageMs < 60_000 -> "30-60"
            else -> ">60"
        }

        private fun tenths(ms: Long): Double = (ms / 100.0).roundToLong() / 10.0
    }
}
