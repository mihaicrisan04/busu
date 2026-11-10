package com.mihaicrisan.busucluj.devtools

import com.mihaicrisan.busucluj.data.convex.ConvexService
import dev.convex.android.ClientException
import dev.convex.android.ServerError
import dev.convex.android.WebSocketState
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** The lookup rule the fixture file is keyed by, the same one iOS applies. */
class FixtureLookupTest {
    private val ffi = FixtureFfi(
        """
        {"actions:getRouteBundle?routeId=14": "any direction",
         "actions:getRouteBundle?routeId=14&tripId=14_1": "one direction",
         "actions:getAllRoutes": [{"routeId": 14.0}],
         "queries:stopArrivals": []}
        """.trimIndent(),
    )

    @Test
    fun `the fixture listing the most matching args wins`() {
        val wide = mapOf("routeId" to "14.0", "includeShapes" to "false")
        assertEquals("\"any direction\"", ffi.answer("actions:getRouteBundle", wide))
        assertEquals("\"one direction\"", ffi.answer("actions:getRouteBundle", wide + ("tripId" to "\"14_1\"")))
    }

    @Test
    fun `a fixture without args answers every call of its function`() {
        assertEquals("[]", ffi.answer("queries:stopArrivals", mapOf("stopId" to "7.0")))
    }

    @Test
    fun `whole numbers key without decimals, and lists and null key nothing`() {
        assertEquals("\"any direction\"", ffi.answer("actions:getRouteBundle", mapOf("routeId" to "14")))
        assertNull(ffi.answer("actions:getRouteBundle", mapOf("routeId" to "14.5")))
        assertNull(ffi.answer("actions:getRouteBundle", mapOf("routeId" to "[14.0]")))
        assertNull(ffi.answer("actions:getRouteBundle", mapOf("routeId" to "null")))
        assertNull(ffi.answer("actions:getRouteBundle", mapOf("routeId" to "\"15\"")))
    }

    @Test
    fun `an answer keeps its wire text`() {
        assertEquals("""[{"routeId":14.0}]""", ffi.answer("actions:getAllRoutes", emptyMap()))
    }

    @Test
    fun `a call no fixture answers fails like a server error, and a mutation succeeds`() {
        assertThrows(ClientException.ServerException::class.java) {
            runBlocking { ffi.action("actions:getAllStops", emptyMap()) }
        }
        assertEquals("null", runBlocking { ffi.mutation("activity:heartbeat", emptyMap()) })
    }
}

/**
 * The recorded `e2e/fixtures/backend.json` through the real client and
 * [ConvexService]: a backend contract change the recording missed fails here.
 */
class FixtureContractTest {
    private val convex = ConvexService(
        fixtureConvexClient(File("../../../e2e/fixtures/backend.json").readText()),
        CoroutineScope(SupervisorJob()),
    )

    @Test
    fun `the socket reads connected`() {
        assertEquals(WebSocketState.CONNECTED, convex.webSocketState.value)
    }

    @Test
    fun `lines, stops and live buses decode`() = runTest {
        assertEquals(setOf("25", "101", "24B"), convex.getAllRoutes().map { it.routeShortName }.toSet())
        assertTrue(convex.getAllStops().any { it.stopName == "Disp. Clăbucet" })
        assertTrue(convex.liveVehicles().first().getOrThrow().isNotEmpty())
        assertEquals(emptyList<Any>(), convex.stopArrivals(1).first().getOrThrow())
    }

    @Test
    fun `timetables decode for every service day and for line 25`() = runTest {
        for (day in listOf("lv", "s", "d")) {
            val rows = convex.getDaySchedules(day)
            assertEquals(setOf("25", "101", "24B"), rows.map { it.routeShortName }.toSet())
            assertTrue(rows.all { it.serviceDay == day && it.inDepartures.isNotEmpty() })
        }
        assertEquals(setOf("lv", "s", "d"), convex.getRouteSchedule("25").map { it.serviceDay }.toSet())
    }

    @Test
    fun `line 25's bundle decodes per direction, with the lines at its stops`() = runTest {
        val routeId = convex.getAllRoutes().first { it.routeShortName == "25" }.routeId
        val bundle = convex.getRouteBundle(routeId, includeShapes = false)!!
        assertEquals("25", bundle.route.routeShortName)
        assertEquals(2, bundle.trips.size)
        assertTrue(bundle.stops.isNotEmpty())

        val other = bundle.trips.first { it.tripId != bundle.activeTrip?.tripId }
        val back = convex.getRouteBundle(routeId, tripId = other.tripId)!!
        assertEquals(other.tripId, back.activeTrip?.tripId)
        assertTrue(back.stops.isNotEmpty())

        val stopIds = (bundle.stops + back.stops).map { it.stopId }.distinct()
        assertTrue(convex.getStopRoutes(stopIds).map { it.stopId }.containsAll(stopIds))
    }

    @Test
    fun `a line outside the recording fails as a server error`() = runTest {
        val error = runCatching { convex.getRouteBundle(999) }.exceptionOrNull()
        assertTrue(error is ServerError)
    }
}
