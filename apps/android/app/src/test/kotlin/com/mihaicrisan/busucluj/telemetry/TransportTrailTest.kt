package com.mihaicrisan.busucluj.telemetry

import android.net.NetworkCapabilities
import com.mihaicrisan.busucluj.data.NetworkInterface
import com.mihaicrisan.busucluj.data.networkInterface
import dev.convex.android.WebSocketState
import io.sentry.Scope
import io.sentry.SentryOptions
import org.junit.Assert.assertEquals
import org.junit.Test

class TransportTrailTest {
    private val launch = 1_000_000L

    private fun s(seconds: Double) = launch + (seconds * 1000).toLong()

    @Test
    fun agesFallIntoFewBuckets() {
        val buckets = listOf(0, 4_900, 5_000, 14_900, 15_000, 29_900, 30_000, 59_900, 60_000, 3_600_000)
            .map { TransportTrail.ageBucket(it.toLong()) }
        assertEquals(listOf("<5", "<5", "5-15", "5-15", "15-30", "15-30", "30-60", "30-60", ">60", ">60"), buckets)
    }

    @Test
    fun beforeAnyReadingEverythingIsUnknown() {
        assertEquals(
            mapOf(
                "ws.state" to "unknown",
                "ws.state_age_s" to "30-60",
                "ws.ever_connected" to "false",
                "net.interface" to "unknown",
                "net.changed_recently" to "false",
            ),
            TransportTrail(launchedAtMs = launch).tags(s(31.0)),
        )
    }

    @Test
    fun aSocketStuckConnectingSinceLaunchNeverConnected() {
        val tags = TransportTrail(launchedAtMs = launch)
            .socketChanged(WebSocketState.CONNECTING, s(1.0))
            .tags(s(31.0))
        assertEquals("connecting", tags["ws.state"])
        assertEquals("30-60", tags["ws.state_age_s"])
        assertEquals("false", tags["ws.ever_connected"])
    }

    @Test
    fun aReconnectKeepsEverConnectedAndRestartsTheAge() {
        val trail = TransportTrail(launchedAtMs = launch)
            .socketChanged(WebSocketState.CONNECTING, launch)
            .socketChanged(WebSocketState.CONNECTED, s(1.0))
            .socketChanged(WebSocketState.CONNECTING, s(50.0))
            // a repeated state isn't a change
            .socketChanged(WebSocketState.CONNECTING, s(55.0))
        val tags = trail.tags(s(58.0))
        assertEquals("connecting", tags["ws.state"])
        assertEquals("5-15", tags["ws.state_age_s"])
        assertEquals("true", tags["ws.ever_connected"])
        assertEquals(8.0, trail.details(s(58.0))["ws_state_age_s"])
    }

    @Test
    fun onlyAnInterfaceSwitchCountsAsANetworkChange() {
        var trail = TransportTrail(launchedAtMs = launch)
            .networkChanged(NetworkInterface.WIFI, launch)
            .networkChanged(NetworkInterface.WIFI, s(5.0))
        assertEquals("false", trail.tags(s(6.0))["net.changed_recently"])

        trail = trail.networkChanged(NetworkInterface.CELLULAR, s(10.0))
        assertEquals("cellular", trail.tags(s(39.0))["net.interface"])
        assertEquals("true", trail.tags(s(39.0))["net.changed_recently"])
        assertEquals(29.0, trail.details(s(39.0))["net_changed_s_ago"])
        assertEquals("false", trail.tags(s(40.0))["net.changed_recently"])
    }

    @Test
    fun interfacesPreferWifiAndReadNoneWhenUnusable() {
        fun interfaceOf(vararg transports: Int, usable: Boolean = true) = networkInterface(usable) { it in transports }
        assertEquals(
            NetworkInterface.WIFI,
            interfaceOf(NetworkCapabilities.TRANSPORT_VPN, NetworkCapabilities.TRANSPORT_WIFI),
        )
        assertEquals(NetworkInterface.CELLULAR, interfaceOf(NetworkCapabilities.TRANSPORT_CELLULAR))
        assertEquals(NetworkInterface.WIRED, interfaceOf(NetworkCapabilities.TRANSPORT_ETHERNET))
        assertEquals(NetworkInterface.OTHER, interfaceOf(NetworkCapabilities.TRANSPORT_VPN))
        assertEquals(NetworkInterface.NONE, interfaceOf(NetworkCapabilities.TRANSPORT_WIFI, usable = false))
    }

    @Test
    fun aTransportReportCarriesTheTagsAndRawSeconds() {
        val scope = Scope(SentryOptions())
        TransportTrail(launchedAtMs = launch)
            .socketChanged(WebSocketState.CONNECTING, launch)
            .networkChanged(NetworkInterface.WIFI, launch)
            .annotate(scope, s(30.04))
        assertEquals(
            mapOf(
                "ws.state" to "connecting",
                "ws.state_age_s" to "30-60",
                "ws.ever_connected" to "false",
                "net.interface" to "wifi",
                "net.changed_recently" to "false",
            ),
            scope.tags,
        )
        assertEquals(mapOf("ws_state_age_s" to 30.0, "since_launch_s" to 30.0), scope.contexts["transport"])
    }
}
