package com.mihaicrisan.busucluj.data

import com.mihaicrisan.busucluj.data.convex.dto.LiveFleet
import com.mihaicrisan.busucluj.data.convex.dto.Vehicle
import dev.convex.android.QuerySubscriber
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.modules.SerializersModule
import kotlinx.serialization.modules.contextual
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

private const val FLEET = "queries:liveFleet"
private const val VEHICLES = "queries:liveVehicles"

private const val UNKNOWN = "[Request ID: 05d1a31f5a121d25] Server Error\nCould not find public function for 'queries:liveFleet'.\n"

private const val VEHICLES_JSON = """[
    {"_id":"a","bikeAccessible":"BIKE_ACCESSIBLE","label":"851","latitude":46.7475123,"longitude":23.6,"routeColor":"#E4002B","routeId":25.0,
     "routeShortName":"25","routeType":3.0,"speed":21.0,"timestamp":"2026-11-02T09:59:30.000Z","tripId":"25_0"},
    {"_id":"b","latitude":46.0,"longitude":23.5432516,"routeId":101.0,"routeShortName":"M26","routeType":11.0,"timestamp":"2026-11-02T09:58:12.345Z"},
    {"_id":"c","label":"7","latitude":46.7,"longitude":23.6,"routeColor":"#E4002B","routeId":25.0,
     "routeShortName":"25","routeType":3.0,"timestamp":"2026-11-02T09:59:30.000Z","tripId":"25_1"}]"""

private const val FLEET_JSON = """{"newestFix":1793613570000.0,
    "routes":{"colors":["#E4002B",null],"ids":[25.0,101.0],"shortNames":["25","M26"],"types":[3.0,11.0]},
    "vehicles":{"ids":["a","b","c"],"labels":["851",null,"7"],"latitudes":[46.7475123,46.0,46.7],"longitudes":[23.6,23.5432516,23.6],
     "routes":[0.0,1.0,0.0],"secondsBeforeNewest":[0.0,77.655,0.0],"tripIds":["25_0",null,"25_1"]}}"""

@OptIn(ExperimentalCoroutinesApi::class)
class VehicleFeedTest {
    private val json = Json {
        ignoreUnknownKeys = true
        serializersModule = SerializersModule { contextual(Double.serializer()) }
    }
    private val asked = mutableListOf<String>()

    /** A backend answering both queries, or one from before liveFleet. */
    private fun TestScope.backend(knowsFleet: Boolean = true) = FakeBackend(backgroundScope).apply {
        answer { name, subscriber ->
            when {
                name == VEHICLES -> subscriber.onUpdate(VEHICLES_JSON)
                knowsFleet -> subscriber.onUpdate(FLEET_JSON)
                else -> subscriber.onError(UNKNOWN, null)
            }
        }
    }

    private fun FakeBackend.answer(script: suspend (String, QuerySubscriber) -> Unit) {
        ffi.onSubscribe = { name, _, subscriber ->
            asked += name
            script(name, subscriber)
        }
    }

    private fun TestScope.launchApp(backend: FakeBackend) {
        asked.clear()
        backend.repository.stop()
        backend.repository.start()
        runCurrent()
    }

    @Test
    fun `both queries give the same buses`() {
        assertEquals(json.decodeFromString<List<Vehicle>>(VEHICLES_JSON), json.decodeFromString<LiveFleet>(FLEET_JSON).toVehicles())
    }

    @Test
    fun `columns that don't line up are refused`() {
        val short = json.decodeFromString<LiveFleet>(FLEET_JSON.replace("""["25_0",null,"25_1"]""", """["25_0"]"""))
        assertThrows(IndexOutOfBoundsException::class.java) { short.toVehicles() }
    }

    @Test
    fun `the first launch shows buses from the older query, the next one from the newer`() = runTest {
        val backend = backend()
        launchApp(backend)
        assertEquals(listOf(VEHICLES, FLEET), asked)
        val before = backend.repository.vehicles.value

        launchApp(backend)
        assertEquals(listOf(FLEET), asked)
        assertEquals(3, before.size)
        assertEquals(before, backend.repository.vehicles.value)
        assertEquals("one open feed, the question closed", 1, backend.ffi.openSubscriptions)
    }

    @Test
    fun `a backend older than the app keeps the older query, with nothing reported`() = runTest {
        val backend = backend(knowsFleet = false)
        repeat(2) {
            launchApp(backend)
            assertEquals(VEHICLES, asked.first())
            assertEquals(3, backend.repository.vehicles.value.size)
        }
        assertEquals(emptyList<Any>(), backend.reports)
    }

    @Test
    fun `a backend rolled back falls back at once and the next launch starts on the older query`() = runTest {
        val backend = backend()
        launchApp(backend)
        backend.answer { name, subscriber -> if (name == FLEET) subscriber.onError(UNKNOWN, null) else subscriber.onUpdate(VEHICLES_JSON) }

        launchApp(backend)
        assertEquals("no backoff in between", listOf(FLEET, VEHICLES, FLEET), asked)
        assertEquals(1, backend.reported("vehicles.subscribe").size)
        assertEquals(1, backend.ffi.openSubscriptions)

        launchApp(backend)
        assertEquals(VEHICLES, asked.first())
    }

    @Test
    fun `a question cut short by leaving the app is asked again on return`() = runTest {
        val backend = backend()
        backend.answer { name, subscriber -> if (name == VEHICLES) subscriber.onUpdate(VEHICLES_JSON) }
        launchApp(backend)
        assertEquals(listOf(VEHICLES, FLEET), asked)

        backend.answer { name, subscriber -> subscriber.onUpdate(if (name == FLEET) FLEET_JSON else VEHICLES_JSON) }
        launchApp(backend)
        assertEquals(listOf(VEHICLES, FLEET), asked)
        launchApp(backend)
        assertEquals(listOf(FLEET), asked)
    }

    @Test
    fun `one server error costs one start, not the whole process`() = runTest {
        val backend = backend()
        launchApp(backend)
        var errors = 1
        backend.answer { name, subscriber ->
            if (name == FLEET && errors-- > 0) subscriber.onError("Server Error", null)
            else subscriber.onUpdate(if (name == FLEET) FLEET_JSON else VEHICLES_JSON)
        }
        launchApp(backend)
        assertEquals(listOf(FLEET, VEHICLES, FLEET), asked)
        launchApp(backend)
        assertEquals(listOf(FLEET), asked)
    }

    @Test
    fun `an answer that can't be decoded falls back too`() = runTest {
        for (broken in listOf("{}", FLEET_JSON.replace("""["a","b","c"]""", """["a","b","c","d"]"""))) {
            asked.clear()
            val backend = backend()
            launchApp(backend)
            backend.answer { name, subscriber -> subscriber.onUpdate(if (name == FLEET) broken else VEHICLES_JSON) }
            launchApp(backend)
            assertEquals(listOf(FLEET, VEHICLES, FLEET), asked)
            assertEquals(1, backend.ffi.openSubscriptions)
        }
    }

    @Test
    fun `a dropped connection asks the newer query again instead of giving it up`() = runTest {
        val backend = backend()
        launchApp(backend)
        var drops = 1
        backend.answer { _, subscriber -> if (drops-- > 0) throw droppedChannel else subscriber.onUpdate(FLEET_JSON) }
        launchApp(backend)
        advanceTimeBy(2_001)
        assertEquals(listOf(FLEET, FLEET), asked)
        assertEquals(emptyList<Any>(), backend.reports)
    }

    @Test
    fun `a connection dropped while asking changes nothing`() = runTest {
        val backend = backend()
        backend.answer { name, subscriber -> if (name == FLEET) throw droppedChannel else subscriber.onUpdate(VEHICLES_JSON) }
        launchApp(backend)
        assertEquals(3, backend.repository.vehicles.value.size)
        assertEquals(emptyList<Any>(), backend.reports)
        assertTrue(VehicleFeed(backend.convex, backend.prefs).updates().first().isSuccess)
        assertEquals(VEHICLES, asked.last())
    }
}
