package com.mihaicrisan.busucluj.data

import dev.convex.android.ClientException
import dev.convex.android.WebSocketState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class OfflineDetectionTest {
    private val stops = "actions:getAllStops"

    /** Started, with the socket connected and the network up. */
    private fun TestScope.connected() = FakeBackend(backgroundScope).also {
        it.repository.start()
        it.ffi.pushSocket(WebSocketState.CONNECTED)
        runCurrent()
    }

    private val FakeBackend.isOffline get() = repository.isOffline.value

    @Test
    fun `a lost network shows offline after 2 s, while the socket still reads connected`() = runTest {
        val backend = connected()
        backend.network.value = false
        advanceTimeBy(1_999)
        assertFalse(backend.isOffline)
        advanceTimeBy(2)
        assertTrue(backend.isOffline)
    }

    @Test
    fun `no network at launch shows offline after 2 s`() = runTest {
        val backend = FakeBackend(backgroundScope)
        backend.network.value = false
        backend.repository.start()
        advanceTimeBy(2_001)
        assertTrue(backend.isOffline)
    }

    @Test
    fun `a blip shorter than 2 s never shows offline`() = runTest {
        val backend = connected()
        val seen = mutableListOf<Boolean>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { backend.repository.isOffline.toList(seen) }
        backend.network.value = false
        advanceTimeBy(1_500)
        backend.network.value = true
        advanceTimeBy(20_000)
        assertEquals(listOf(false), seen)
    }

    @Test
    fun `the network coming back clears offline and recovers what failed, with no reconnect`() = runTest {
        val backend = FakeBackend(backgroundScope)
        var networkUp = false
        backend.ffi.action(stops) { if (networkUp) "[${stopJson(1)}]" else throw ClientException.ServerException("offline") }
        backend.network.value = false
        backend.repository.start()
        backend.ffi.pushSocket(WebSocketState.CONNECTED)
        advanceTimeBy(2_001)
        assertTrue(backend.repository.allStops.value.isEmpty())
        assertTrue(backend.isOffline)

        networkUp = true
        backend.network.value = true
        runCurrent()
        assertFalse(backend.isOffline)
        assertEquals(1, backend.repository.allStops.value.size)
    }

    @Test
    fun `the network coming back recovers nothing once the repository stopped`() = runTest {
        val backend = connected()
        backend.repository.stop()
        backend.network.value = false
        runCurrent()
        val passes = backend.repository.recoveryToken.value
        backend.network.value = true
        runCurrent()
        assertEquals(passes, backend.repository.recoveryToken.value)
    }

    @Test
    fun `a dropped socket with the network up still waits the 10 s grace`() = runTest {
        val backend = connected()
        backend.ffi.pushSocket(WebSocketState.CONNECTING)
        advanceTimeBy(9_999)
        assertFalse(backend.isOffline)
        advanceTimeBy(2)
        assertTrue(backend.isOffline)

        backend.ffi.pushSocket(WebSocketState.CONNECTED)
        runCurrent()
        assertFalse(backend.isOffline)
    }

    @Test
    fun `the network back doesn't clear offline while the socket is still down`() = runTest {
        val backend = connected()
        backend.network.value = false
        backend.ffi.pushSocket(WebSocketState.CONNECTING)
        advanceTimeBy(10_001)
        backend.network.value = true
        runCurrent()
        assertTrue(backend.isOffline)
    }

    @Test
    fun `a forced status still wins over a lost network`() = runTest {
        val backend = connected()
        backend.network.value = false
        advanceTimeBy(2_001)
        val status = { override: StateOverride -> override.status(backend.isOffline, hasVehicles = true, firstTickAtMs = 0, nowMs = 0) }
        assertEquals(LiveStatus.OFFLINE, status(StateOverride()))
        assertEquals(LiveStatus.RUNNING, status(StateOverride(LiveStatus.RUNNING)))
        assertEquals(LiveStatus.LOADING, status(StateOverride(holdLoading = true)))

        backend.network.value = true
        runCurrent()
        assertEquals(LiveStatus.OFFLINE, status(StateOverride(LiveStatus.OFFLINE)))
    }
}
