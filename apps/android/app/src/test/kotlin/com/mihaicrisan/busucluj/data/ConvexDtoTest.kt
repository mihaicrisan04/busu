package com.mihaicrisan.busucluj.data

import com.mihaicrisan.busucluj.data.convex.dto.PlainRoute
import com.mihaicrisan.busucluj.data.convex.dto.PlainStop
import com.mihaicrisan.busucluj.data.convex.dto.StopArrival
import com.mihaicrisan.busucluj.data.convex.dto.StopDayLine
import com.mihaicrisan.busucluj.data.convex.dto.StopPass
import com.mihaicrisan.busucluj.data.convex.dto.Vehicle
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.modules.SerializersModule
import kotlinx.serialization.modules.contextual
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Payloads captured verbatim from the deployment — `v.number()` reaches the
 * client as `1.0`, and Convex omits undefined fields entirely rather than
 * sending null. The SDK's own Json instance is internal, so this mirrors its
 * config (it registers a contextual Double that also unwraps `{"$float": …}`).
 */
class ConvexDtoTest {
    private val jsonApi = Json {
        ignoreUnknownKeys = true
        allowSpecialFloatingPointValues = true
        serializersModule = SerializersModule { contextual(Double.serializer()) }
    }

    @Test
    fun `route decodes float64 ids and ignores the creation time`() {
        val json = """
            {"_creationTime":1762599309597.814,"_id":"jh794c","agencyId":2.0,
             "routeColor":"#f3513c","routeDesc":"Str. Bucium - P-ta 1 Mai","routeId":1.0,
             "routeLongName":"Str. Bucium - P-ta 1 Mai","routeShortName":"1","routeType":11.0}
        """.trimIndent()
        val route = jsonApi.decodeFromString<PlainRoute>(json)
        assertEquals(1, route.routeId)
        assertEquals(11, route.routeType)
        assertEquals(2, route.agencyId)
        assertEquals("jh794c", route.id)
    }

    @Test
    fun `vehicle decodes with tripId and speed omitted`() {
        val json = """
            {"_id":"k577z0","bikeAccessible":"BIKE_INACCESSIBLE","label":"848",
             "latitude":46.7871533,"longitude":23.6284583,"routeColor":"#f3513c",
             "routeId":82.0,"routeShortName":"M43","routeType":3.0,
             "timestamp":"2026-03-02T19:21:11.000Z",
             "wheelchairAccessible":"WHEELCHAIR_ACCESSIBLE"}
        """.trimIndent()
        val vehicle = jsonApi.decodeFromString<Vehicle>(json)
        assertEquals(82, vehicle.routeId)
        assertEquals(46.7871533, vehicle.coordinate.latitude, 1e-9)
        assertNull(vehicle.tripId)
        assertNull(vehicle.speed)
        assertTrue(vehicle.isWheelchairAccessible)
        assertFalse(vehicle.isBikeAccessible)
    }

    @Test
    fun `stop decodes with the optional columns absent`() {
        val json = """
            {"_id":"jh7x","stopId":1234.0,"stopName":"Piata Unirii",
             "stopLat":46.7693,"stopLon":23.5899}
        """.trimIndent()
        val stop = jsonApi.decodeFromString<PlainStop>(json)
        assertEquals(1234, stop.stopId)
        assertNull(stop.locationType)
        assertNull(stop.stopDesc)
    }

    @Test
    fun `stop arrival decodes eta counters`() {
        val json = """
            {"vehicleId":"k57a","routeId":29.0,"routeShortName":"35","routeType":3.0,
             "tripId":"t1","headsign":"Gara","etaMinutes":7.0,"stopsAway":3.0,"positionAt":1762199400000.0}
        """.trimIndent()
        val arrival = jsonApi.decodeFromString<StopArrival>(json)
        assertEquals(7, arrival.etaMinutes)
        assertEquals(3, arrival.stopsAway)
        assertNull(arrival.label)
    }

    @Test
    fun `stop arrival reads the position time, and ignores keys it doesn't know`() {
        val json = """
            {"vehicleId":"k57a","routeId":29.0,"routeShortName":"35","routeType":3.0,
             "tripId":"t1","headsign":"Gara","etaMinutes":7.0,"stopsAway":3.0,
             "positionAt":1762199400000.0,"etaSource":"learned","confidence":0.8}
        """.trimIndent()
        val arrival = jsonApi.decodeFromString<StopArrival>(json)
        assertEquals(1762199400000.0, arrival.positionAt, 0.0)
    }

    @Test
    fun `stop day timetable decodes each line's passes`() {
        val json = """
            [{"routeShortName":"25","routeType":3.0,"directionId":0.0,"headsign":"Unirii",
              "passes":[1762199400000.0,1762200300000.0],"routeId":12.0}]
        """.trimIndent()
        val lines = jsonApi.decodeFromString<List<StopDayLine>>(json)
        assertEquals(listOf(1762199400000.0, 1762200300000.0), lines.single().passes)
        assertEquals(0, lines.single().directionId)
    }

    @Test
    fun `a timetable time is approximate unless the backend says it's the published departure`() {
        val day = """
            [{"routeShortName":"25","routeType":3.0,"directionId":0.0,"headsign":"Unirii","passes":[1762199400000.0]},
             {"routeShortName":"35","routeType":3.0,"directionId":1.0,"headsign":"Gara","passes":[1762199400000.0],"exact":true}]
        """.trimIndent()
        assertEquals(listOf(false, true), jsonApi.decodeFromString<List<StopDayLine>>(day).map { it.exact })
        val pass = """
            {"routeId":12.0,"routeShortName":"25","routeType":3.0,"tripId":"12_0","directionId":0.0,
             "headsign":"Unirii","time":"23:05","at":1762199400000.0}
        """.trimIndent()
        assertFalse(jsonApi.decodeFromString<StopPass>(pass).exact)
        assertTrue(jsonApi.decodeFromString<StopPass>(pass.replace("}", ""","exact":true}""")).exact)
    }

    @Test
    fun `contextual doubles decode without a registered serializer, as the widgets' plain HTTP reads them`() {
        val json = """
            {"vehicleId":"k57a","routeId":29.0,"routeShortName":"35","routeType":3.0,
             "tripId":"t1","headsign":"Gara","etaMinutes":7.0,"stopsAway":3.0,"positionAt":1762199400000.0}
        """.trimIndent()
        val arrival = Json { ignoreUnknownKeys = true }.decodeFromString<StopArrival>(json)
        assertEquals(1762199400000.0, arrival.positionAt, 0.0)
    }
}
