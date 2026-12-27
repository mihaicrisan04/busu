package com.mihaicrisan.busucluj.feature.map

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.mihaicrisan.busucluj.data.FakeBackend
import com.mihaicrisan.busucluj.data.convex.dto.PlainStop
import com.mihaicrisan.busucluj.data.local.ShapeCacheMetadata
import com.mihaicrisan.busucluj.data.localRoute
import com.mihaicrisan.busucluj.data.model.StationLine
import com.mihaicrisan.busucluj.data.routeJson
import com.mihaicrisan.busucluj.data.model.Coordinate
import com.mihaicrisan.busucluj.data.tripShapeJson
import com.mihaicrisan.busucluj.station.StationTimes
import com.mihaicrisan.busucluj.telemetry.AnalyticsEvent.StopViewOrigin
import dev.convex.android.ClientException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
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
import java.time.Instant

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
    fun `an encoded line draws, and draws again from the shape cache`() = runTest {
        val backend = backend()
        backend.ffi.action(bundles) { args ->
            val polyline = if (args.getValue("includeShapes") == "true") "_trexA_fy~k@owH?" else ""
            assertEquals("true", args.getValue("encodedShapes"))
            assertEquals("a station has no use for the stops", "false", args.getValue("includeStops"))
            bundleJson(25, withPoints = false).replace("\"points\":[]", "\"points\":[],\"polyline\":\"$polyline\"")
        }
        val line = listOf(Coordinate(46.77, 23.59), Coordinate(46.775, 23.59))
        repeat(2) {
            assertEquals(line, StationRouteShapes(backend.repository).routes(setOf(key(25, "25_0"))).single().coordinates)
        }
        assertEquals(listOf("true", "false"), backend.bundleCalls().map { it.getValue("includeShapes") })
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

    @Test
    fun `a fresh cache that lacks the line's shapes fetches them after all`() = runTest {
        val backend = backend()
        listOf("25_0", "25_1").forEach { backend.shapeDao.metadata[it] = ShapeCacheMetadata(it, backend.now, pointCount = 3) }
        val routes = StationRouteShapes(backend.repository).routes(setOf(key(25, "25_0")))
        assertEquals(listOf("false", "true"), backend.bundleCalls().map { it.getValue("includeShapes") })
        assertEquals(3, routes.single().coordinates.size)
    }

    private val station = PlainStop(id = "", stopId = 7, stopName = "Memorandumului", stopLat = 46.77, stopLon = 23.58)
    private val otherStation = PlainStop(id = "", stopId = 9, stopName = "Piața Unirii", stopLat = 46.769, stopLon = 23.59)

    /** Each station's lines, as its feed would answer them. */
    private val serving = mutableMapOf<Int, MutableStateFlow<List<StationLine>?>>()

    private fun lines(stopId: Int) = serving.getOrPut(stopId) { MutableStateFlow(null) }

    private val linesOnMap = MutableStateFlow(true)
    private val started = MutableStateFlow(true)

    private suspend fun map(backend: FakeBackend): MapViewModel {
        backend.routeDao.upsert(listOf(localRoute(25)))
        backend.repository.recover()
        return ViewModelProvider(
            store,
            viewModelFactory {
                initializer {
                    MapViewModel(
                        repository = backend.repository,
                        stationVehicles = { MutableStateFlow(null) },
                        stationLines = ::lines,
                        linesOnMap = linesOnMap,
                        isStarted = started,
                        openOnLockScreen = {},
                    )
                }
            },
        )[MapViewModel::class.java]
    }

    private fun line(routeId: Int, tripId: String, routeType: Int = 3) = StationLine(
        tripId = tripId,
        routeId = routeId,
        routeShortName = "$routeId",
        routeType = routeType,
        headsign = "H",
        arrival = null,
        time = StationTimes.Time.Scheduled(Instant.EPOCH, exact = true),
        later = emptyList(),
        minutesAway = 0,
    )

    @Test
    fun `a station's route keys are the lines and directions its rows run`() {
        val lines = listOf(line(35, "35_0", 11), line(9, "9_1"), line(9, "9_1"))
        assertEquals(setOf(key(35, "35_0", routeType = 11), key(9, "9_1")), lines.routeKeys())
    }

    @Test
    fun `the top station draws its lines, a line over it hides them and closing takes them away`() = runTest {
        val backend = backend()
        val map = map(backend)
        val drawn = { map.state.value.shownStationRoutes.map { it.shapeId } }

        map.openStation(station, StopViewOrigin.Search)
        lines(7).value = listOf(line(25, "25_0"), line(25, "25_1"))
        runCurrent()
        assertEquals(listOf("25_0", "25_1"), drawn())

        map.pushLine(25)
        runCurrent()
        assertEquals("a line on top draws its own route", emptyList<String>(), drawn())
        val calls = backend.bundleCalls().size
        map.pop()
        assertEquals("back on top, with no blink", listOf("25_0", "25_1"), drawn())
        runCurrent()
        assertEquals(listOf("25_0", "25_1"), drawn())
        assertEquals("nothing loads again", calls, backend.bundleCalls().size)

        linesOnMap.value = false
        runCurrent()
        assertEquals("Settings turned them off", emptyList<String>(), drawn())
        linesOnMap.value = true
        runCurrent()
        assertEquals(listOf("25_0", "25_1"), drawn())

        map.close()
        runCurrent()
        assertTrue(map.state.value.stationRoutes.isEmpty())
    }

    @Test
    fun `a covered station loads nothing for the map`() = runTest {
        val backend = backend()
        val map = map(backend)
        map.openStation(station, StopViewOrigin.Search)
        map.pushStation(otherStation)
        runCurrent()

        lines(7).value = listOf(line(25, "25_0"))
        runCurrent()
        assertTrue(backend.bundleCalls().isEmpty())
        assertTrue(map.state.value.stationRoutes.isEmpty())

        lines(9).value = listOf(line(25, "25_1"))
        runCurrent()
        assertEquals(listOf("25_1"), map.state.value.shownStationRoutes.map { it.shapeId })
    }

    @Test
    fun `a station in the background loads nothing for the map`() = runTest {
        val backend = backend()
        val map = map(backend)
        map.openStation(station, StopViewOrigin.Search)
        runCurrent()
        started.value = false
        runCurrent()

        lines(7).value = listOf(line(25, "25_0"))
        runCurrent()
        assertTrue(backend.bundleCalls().isEmpty())

        started.value = true
        runCurrent()
        assertEquals(listOf("25_0"), map.state.value.shownStationRoutes.map { it.shapeId })
    }

    @Test
    fun `a station reopened draws its lines again`() = runTest {
        val map = map(backend())
        lines(7).value = listOf(line(25, "25_0"))
        map.openStation(station, StopViewOrigin.Search)
        runCurrent()
        map.close()
        runCurrent()
        map.openStation(station, StopViewOrigin.Search)
        runCurrent()
        assertEquals(listOf("25_0"), map.state.value.shownStationRoutes.map { it.shapeId })
    }
}
