package com.mihaicrisan.busucluj.feature.map

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.mihaicrisan.busucluj.data.FakeBackend
import com.mihaicrisan.busucluj.data.convex.dto.PlainStop
import com.mihaicrisan.busucluj.data.localRoute
import com.mihaicrisan.busucluj.data.routeJson
import com.mihaicrisan.busucluj.data.tripShapeJson
import com.mihaicrisan.busucluj.telemetry.AnalyticsEvent.LineViewOrigin
import com.mihaicrisan.busucluj.telemetry.AnalyticsEvent.StopViewOrigin
import dev.convex.android.ClientException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** An open station's lines, drawn on the map: each line's trips and polylines
 *  load once a launch, the polylines from the shape cache while fresh there. */
@OptIn(ExperimentalCoroutinesApi::class)
class StationRouteShapesTest {
    private val store = ViewModelStore()

    @Before
    fun setUp() = Dispatchers.setMain(StandardTestDispatcher())

    @After
    fun tearDown() {
        store.clear()
        Dispatchers.resetMain()
    }

    private val bundles = "actions:getRouteBundle"

    /** Line [routeId] runs "{routeId}_0" out and "{routeId}_1" back, plus a short
     *  working out on the outbound shape. Points only when asked for. */
    private fun bundleJson(routeId: Int, withPoints: Boolean): String {
        fun trip(tripId: String, direction: Int) =
            """{"_id":"$tripId","routeId":$routeId.0,"tripId":"$tripId","tripHeadsign":"H","directionId":$direction.0,"shapeId":"${routeId}_$direction"}"""
        val trips = listOf(trip("${routeId}_0", 0), trip("${routeId}_1", 1), trip("${routeId}_short", 0))
        val shapes = (0..1).map { tripShapeJson(routeId, it, shapeId = "${routeId}_$it", points = if (withPoints) 3 else 0) }
        return """{"route":${routeJson(routeId)},"trips":${trips.joinToString(",", "[", "]")},"shapes":${shapes.joinToString(",", "[", "]")},"stops":[]}"""
    }

    private fun TestScope.backend(down: () -> Boolean = { false }) = FakeBackend(backgroundScope).apply {
        ffi.action(bundles) { args ->
            if (down()) throw ClientException.ServerException("down")
            bundleJson(args.getValue("routeId").toDouble().toInt(), withPoints = args.getValue("includeShapes") == "true")
        }
    }

    private fun FakeBackend.bundleCalls() = ffi.callArgs.filter { it.first == bundles }.map { it.second }

    private fun key(routeId: Int, tripId: String, routeType: Int = 3) = StationRouteKey(routeId, tripId, routeType)

    @Test
    fun `each trip draws its line's shape, once per shape however many trips run it`() = runTest {
        val backend = backend()
        val routes = StationRouteShapes(backend.repository).routes(
            setOf(key(25, "25_0"), key(25, "25_short"), key(30, "30_1", routeType = 11), key(30, "unknown")),
        )
        assertEquals(listOf("25_0", "30_1"), routes.map { it.shapeId })
        assertEquals(listOf(3, 11), routes.map { it.routeType })
        assertTrue(routes.all { it.coordinates.size == 3 })
    }

    @Test
    fun `each line loads once a launch`() = runTest {
        val backend = backend()
        val shapes = StationRouteShapes(backend.repository)
        shapes.routes(setOf(key(25, "25_0"), key(30, "30_0")))
        shapes.routes(setOf(key(25, "25_1"), key(31, "31_0")))
        assertEquals(listOf(25, 30, 31), backend.bundleCalls().map { it.getValue("routeId").toDouble().toInt() }.sorted())
    }

    @Test
    fun `a later launch draws from the shape cache without asking for the points`() = runTest {
        val backend = backend()
        StationRouteShapes(backend.repository).routes(setOf(key(25, "25_0")))
        val routes = StationRouteShapes(backend.repository).routes(setOf(key(25, "25_0")))
        assertEquals(listOf("true", "false"), backend.bundleCalls().map { it.getValue("includeShapes") })
        assertEquals(3, routes.single().coordinates.size)
    }

    @Test
    fun `a line that failed to load is asked again the next time`() = runTest {
        var down = true
        val backend = backend { down }
        val shapes = StationRouteShapes(backend.repository)
        assertTrue(shapes.routes(setOf(key(25, "25_0"))).isEmpty())
        down = false
        assertEquals(listOf("25_0"), shapes.routes(setOf(key(25, "25_0"))).map { it.shapeId })
    }

    private val station = PlainStop(id = "", stopId = 7, stopName = "Memorandumului", stopLat = 46.77, stopLon = 23.58)

    @Test
    fun `an open station draws its lines while the setting is on and closing takes them away`() = runTest {
        val backend = backend()
        backend.routeDao.upsert(listOf(localRoute(25)))
        backend.repository.recover()
        val shown = MutableStateFlow(false)
        val map = ViewModelProvider(
            store,
            viewModelFactory {
                initializer {
                    MapViewModel(
                        repository = backend.repository,
                        stationVehicles = { MutableStateFlow(null) },
                        stationRouteKeys = { shown.map { on -> if (on) setOf(key(25, "25_0"), key(25, "25_1")) else emptySet() } },
                    )
                }
            },
        )[MapViewModel::class.java]
        val drawn = { map.state.value.shownStationRoutes.map { it.shapeId } }

        map.openStation(station, StopViewOrigin.Search)
        runCurrent()
        assertEquals(emptyList<String>(), drawn())

        shown.value = true
        runCurrent()
        assertEquals(listOf("25_0", "25_1"), drawn())

        map.pushLine(25)
        runCurrent()
        assertEquals("a line on top draws its own route", emptyList<String>(), drawn())
        map.pop()
        runCurrent()
        assertEquals(listOf("25_0", "25_1"), drawn())

        shown.value = false
        runCurrent()
        assertEquals(emptyList<String>(), drawn())

        shown.value = true
        runCurrent()
        map.close()
        runCurrent()
        assertTrue(map.state.value.stationRoutes.isEmpty())
    }
}
