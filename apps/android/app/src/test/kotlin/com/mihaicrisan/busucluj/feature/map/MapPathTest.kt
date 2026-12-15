package com.mihaicrisan.busucluj.feature.map

import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.mihaicrisan.busucluj.data.FakeBackend
import com.mihaicrisan.busucluj.data.convex.dto.PlainStop
import com.mihaicrisan.busucluj.data.convex.dto.Vehicle
import com.mihaicrisan.busucluj.data.localRoute
import com.mihaicrisan.busucluj.data.model.StationLine
import com.mihaicrisan.busucluj.feature.map.sheet.SheetAnchor
import com.mihaicrisan.busucluj.feature.map.sheet.StationPeekHeight
import com.mihaicrisan.busucluj.station.StationTimes
import com.mihaicrisan.busucluj.telemetry.AnalyticsEvent.LineViewOrigin
import com.mihaicrisan.busucluj.telemetry.AnalyticsEvent.StopViewOrigin
import dev.convex.android.QuerySubscriber
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Instant

/** The map's sheet is a stack of stations and lines, and the map shows the
 *  buses of whichever is on top. */
@OptIn(ExperimentalCoroutinesApi::class)
class MapPathTest {
    private val store = ViewModelStore()

    @Before
    fun setUp() = Dispatchers.setMain(StandardTestDispatcher())

    @After
    fun tearDown() {
        store.clear()
        Dispatchers.resetMain()
    }

    private val station = PlainStop(id = "", stopId = 7, stopName = "Memorandumului", stopLat = 46.77, stopLon = 23.58)
    private val otherStation = PlainStop(id = "", stopId = 9, stopName = "Piața Unirii", stopLat = 46.769, stopLon = 23.59)

    private fun bus(id: String, line: Int) = Vehicle(
        id = id,
        latitude = 46.78,
        longitude = 23.6,
        routeId = line,
        routeShortName = "$line",
        routeType = 3,
    )

    private val fleet = listOf(bus("a", 25), bus("b", 25), bus("c", 30))

    private fun shown(
        path: List<MapDestination>,
        arriving: Map<Int, Set<String>> = emptyMap(),
        hidesVehicles: Boolean = false,
    ) = MapVehicleFilter(hidesVehicles, path, arriving)(fleet).map { it.id }

    /** Each station's live buses, as its feed would answer them. */
    private val arriving = mutableMapOf<Int, MutableStateFlow<Set<String>?>>()

    private fun feed(stopId: Int) = arriving.getOrPut(stopId) { MutableStateFlow(null) }

    /** Each station's lines, as its feed would answer them. */
    private val serving = mutableMapOf<Int, MutableStateFlow<List<StationLine>?>>()

    private fun lines(stopId: Int) = serving.getOrPut(stopId) { MutableStateFlow(null) }

    /** The app is in front. */
    private val started = MutableStateFlow(true)

    private fun TestScope.map(): MapViewModel {
        val backend = FakeBackend(backgroundScope)
        return ViewModelProvider(
            store,
            viewModelFactory {
                initializer {
                    MapViewModel(
                        backend.repository,
                        stationVehicles = ::feed,
                        // like the repository's, a feed (re)started is loading until it answers
                        stationLines = { lines(it).onStart { emit(null) } },
                        linesOnMap = flowOf(false),
                        isStarted = started,
                        openOnLockScreen = {},
                    )
                }
            },
        )[MapViewModel::class.java]
    }

    private val MapViewModel.path get() = state.value.path
    private val MapViewModel.selection get() = state.value.selection
    private val MapViewModel.selectedStopId get() = state.value.selectedStopId

    // which buses the map shows

    @Test
    fun `nothing open shows every bus`() {
        assertEquals(listOf("a", "b", "c"), shown(emptyList()))
    }

    @Test
    fun `an open station shows only the buses heading to it`() {
        assertEquals(listOf("a", "c"), shown(listOf(MapDestination.Station(station)), arriving = mapOf(7 to setOf("a", "c"))))
    }

    @Test
    fun `a station with no live arrivals shows no bus`() {
        assertTrue(shown(listOf(MapDestination.Station(station)), arriving = mapOf(7 to emptySet())).isEmpty())
    }

    @Test
    fun `a line on top of a station wins`() {
        val line = MapDestination.Line(RouteSelection(bus("c", 30)))
        assertEquals(listOf("c"), shown(listOf(MapDestination.Station(station), line), arriving = mapOf(7 to setOf("a"))))
    }

    @Test
    fun `a station on top of a line shows its own buses`() {
        val line = MapDestination.Line(RouteSelection(bus("c", 30)))
        assertEquals(listOf("a"), shown(listOf(line, MapDestination.Station(station)), arriving = mapOf(7 to setOf("a"))))
    }

    @Test
    fun `a station still loading keeps what was shown under it`() {
        val line = MapDestination.Line(RouteSelection(bus("a", 25)))
        assertEquals(listOf("a", "b", "c"), shown(listOf(MapDestination.Station(station))))
        assertEquals(listOf("a", "b"), shown(listOf(line, MapDestination.Station(station))))
    }

    @Test
    fun `the override hides every bus whatever is open`() {
        val line = MapDestination.Line(RouteSelection(bus("a", 25)))
        assertTrue(shown(emptyList(), hidesVehicles = true).isEmpty())
        assertTrue(shown(listOf(line), hidesVehicles = true).isEmpty())
        assertTrue(shown(listOf(MapDestination.Station(station)), arriving = mapOf(7 to setOf("a")), hidesVehicles = true).isEmpty())
    }

    // the open station's buses, as the repository's feeds answer them

    /** The fleet on the live feed; each station's arrivals answer once [answerArrivals] runs. */
    private fun TestScope.liveMap(): Pair<MapViewModel, (List<String>) -> Unit> {
        val backend = FakeBackend(backgroundScope)
        var arrivals: QuerySubscriber? = null
        backend.ffi.onSubscribe = { name, _, subscriber ->
            when (name) {
                "queries:liveVehicles" -> subscriber.onUpdate(fleet.joinToString(",", "[", "]") { vehicleJson(it) })
                "queries:stopArrivals" -> arrivals = subscriber
                "queries:busStopEtas" -> busStopEtas += subscriber
            }
        }
        backend.repository.start()
        val map = ViewModelProvider(
            store,
            // the lines' clock would keep virtual time from ever going idle
            viewModelFactory { initializer { MapViewModel(backend.repository, stationLines = { flowOf(null) }, linesOnMap = flowOf(false), openOnLockScreen = {}) } },
        )[MapViewModel::class.java]
        backgroundScope.launch { map.vehicles.collect {} }
        runCurrent()
        return map to { ids -> arrivals!!.onUpdate(ids.joinToString(",", "[", "]") { arrivalJson(it) }) }
    }

    private fun vehicleJson(bus: Vehicle) =
        """{"_id":"${bus.id}","latitude":46.78,"longitude":23.6,"routeId":${bus.routeId}.0,"routeShortName":"${bus.routeShortName}","routeType":3.0}"""

    private fun arrivalJson(vehicleId: String) =
        """{"vehicleId":"$vehicleId","routeId":25.0,"routeShortName":"25","routeType":3.0,"tripId":"t-$vehicleId",""" +
            """"headsign":"Unirii","etaMinutes":3.0,"stopsAway":1.0,"positionAt":1.8e12}"""

    private val MapViewModel.shownIds get() = vehicles.value.map { it.id }

    /** Every stop minutes feed opened, one per tapped bus. */
    private val busStopEtas = mutableListOf<QuerySubscriber>()

    private fun QuerySubscriber.answer(vararg etas: Pair<Int, Int>) =
        onUpdate(etas.joinToString(",", "[", "]") { (stop, eta) -> """{"stopId":$stop.0,"etaMinutes":$eta.0}""" })

    @Test
    fun `the tapped bus's minutes to every stop ahead follow it and go when another bus is tapped`() = runTest {
        val (map, _) = liveMap()
        backgroundScope.launch { map.routeStopMinutes.collect {} }
        map.selectVehicle(bus("a", 25))
        runCurrent()
        val feed = busStopEtas.single()
        feed.answer(7 to 2, 8 to 5)
        runCurrent()
        assertEquals(mapOf(7 to 2, 8 to 5), map.routeStopMinutes.value)

        // past stop 7
        feed.answer(8 to 4)
        runCurrent()
        assertEquals(mapOf(8 to 4), map.routeStopMinutes.value)

        map.selectVehicle(bus("b", 25))
        runCurrent()
        assertEquals(emptyMap<Int, Int>(), map.routeStopMinutes.value)
        assertEquals(2, busStopEtas.size)
    }

    @Test
    fun `a station over the bus's line keeps the line sheet's minutes live until the line closes`() = runTest {
        val (map, _) = liveMap()
        backgroundScope.launch { map.routeStopMinutes.collect {} }
        backgroundScope.launch { map.busStopMinutes.collect {} }
        map.selectVehicle(bus("a", 25))
        runCurrent()
        val feed = busStopEtas.single()
        feed.answer(7 to 2)
        runCurrent()

        map.pushStation(station)
        runCurrent()

        // the map's labels go with the line, the covered sheet keeps its numbers
        assertEquals(emptyMap<Int, Int>(), map.routeStopMinutes.value)
        assertEquals(mapOf(7 to 2), map.busStopMinutes.value.of("a"))
        feed.answer(7 to 1)
        runCurrent()
        assertEquals(mapOf(7 to 1), map.busStopMinutes.value.of("a"))
        assertEquals(1, busStopEtas.size)

        // tapped again later, the bus starts with no minutes
        map.close()
        runCurrent()
        assertEquals(null, map.busStopMinutes.value)
    }

    @Test
    fun `an open station keeps only its buses and closing brings every bus back`() = runTest {
        val (map, answerArrivals) = liveMap()
        map.openStation(station, StopViewOrigin.Search)
        runCurrent()
        answerArrivals(listOf("a", "c"))
        runCurrent()
        assertEquals(listOf("a", "c"), map.shownIds)

        map.close()
        runCurrent()
        assertEquals(listOf("a", "b", "c"), map.shownIds)
    }

    @Test
    fun `an open station with no live arrivals shows no bus`() = runTest {
        val (map, answerArrivals) = liveMap()
        map.openStation(station, StopViewOrigin.Search)
        runCurrent()
        answerArrivals(emptyList())
        runCurrent()
        assertTrue(map.shownIds.isEmpty())
    }

    @Test
    fun `an open station keeps every bus until its arrivals land`() = runTest {
        val (map, answerArrivals) = liveMap()
        map.openStation(station, StopViewOrigin.Search)
        runCurrent()
        assertEquals(listOf("a", "b", "c"), map.shownIds)

        answerArrivals(listOf("b"))
        runCurrent()
        assertEquals(listOf("b"), map.shownIds)
    }

    // moving through the stack

    @Test
    fun `a bus in a station pushes its line and back returns to the station`() = runTest {
        val map = map()
        map.selectStation(station)
        runCurrent()
        feed(7).value = setOf("a")
        runCurrent()
        assertEquals(7, map.selectedStopId)

        map.selectVehicle(bus("a", 25))
        assertEquals(2, map.path.size)
        assertEquals("a", map.selection?.tappedVehicleId)
        assertNull(map.selectedStopId)

        map.pop()
        assertEquals(listOf(MapDestination.Station(station)), map.path)
        assertNull(map.selection)
        assertEquals(mapOf(7 to setOf("a")), map.state.value.stationVehicleIds)
    }

    @Test
    fun `a stop on a line pushes its station and close clears everything`() = runTest {
        val map = map()
        map.selectVehicle(bus("a", 25))
        map.pushStation(station)
        runCurrent()
        feed(7).value = setOf("c")
        runCurrent()
        assertEquals(2, map.path.size)
        assertEquals(7, map.selectedStopId)
        assertEquals(mapOf(7 to setOf("c")), map.state.value.stationVehicleIds)

        map.close()
        assertTrue(map.path.isEmpty())
        assertTrue(map.state.value.stationVehicleIds.isEmpty())

        // a closed station stops listening to its feed
        feed(7).value = setOf("x")
        runCurrent()
        assertTrue(map.state.value.stationVehicleIds.isEmpty())
    }

    @Test
    fun `another bus of the line on top takes its place`() = runTest {
        val map = map()
        map.selectVehicle(bus("a", 25))
        map.selectVehicle(bus("b", 25))
        assertEquals(1, map.path.size)
        assertEquals("b", map.selection?.tappedVehicleId)

        map.selectVehicle(bus("c", 30))
        assertEquals(2, map.path.size)
    }

    @Test
    fun `a station from off the map replaces what was open`() = runTest {
        val map = map()
        map.selectVehicle(bus("a", 25))
        map.openStation(station, StopViewOrigin.Search)
        assertEquals(listOf(MapDestination.Station(station)), map.path)
    }

    @Test
    fun `a line from off the map replaces what was open on its direction`() = runTest {
        val map = map()
        map.selectVehicle(bus("a", 25))
        map.pushStation(station)
        map.openLine(localRoute(30), LineViewOrigin.Schedules, direction = 1)
        assertEquals(1, map.path.size)
        assertEquals(30, map.selection?.routeId)
        assertEquals(1, map.selection?.direction)
        assertEquals(1, map.state.value.details.direction)

        map.pushStation(station)
        map.pop()
        assertEquals(1, map.selection?.direction)
    }

    @Test
    fun `a line reopened on another direction is a new screen`() {
        val onward = MapDestination.Line(RouteSelection(localRoute(30), direction = 0))
        val back = MapDestination.Line(RouteSelection(localRoute(30), direction = 1))
        val anyBus = MapDestination.Line(RouteSelection(bus("a", 30)))
        val otherBus = MapDestination.Line(RouteSelection(bus("c", 30)))
        assertNotEquals(onward.screenId, back.screenId)
        assertEquals(anyBus.screenId, otherBus.screenId)
    }

    @Test
    fun `a pin tapped over a station takes its place`() = runTest {
        val map = map()
        map.selectStation(station)
        map.selectStation(otherStation)
        assertEquals(listOf(MapDestination.Station(otherStation)), map.path)
        assertEquals(9, map.selectedStopId)
    }

    @Test
    fun `a pin tapped over a line pushes so back returns to the line`() = runTest {
        val map = map()
        map.selectVehicle(bus("a", 25))
        map.selectStation(station)
        map.selectStation(otherStation)
        assertEquals(2, map.path.size)
        assertEquals(9, map.selectedStopId)

        map.pop()
        assertEquals(25, map.selection?.routeId)
    }

    /** Android's system back: one screen at a time, then the sheet closes. */
    @Test
    fun `back pops one screen at a time and closes at the root`() = runTest {
        val map = map()
        map.selectStation(station)
        map.selectVehicle(bus("a", 25))
        map.pop()
        assertEquals(listOf(MapDestination.Station(station)), map.path)

        map.pop()
        assertTrue(map.path.isEmpty())
    }

    @Test
    fun `back restores the camera the screen was left at`() = runTest {
        val map = map()
        val before = map.region.value.center
        map.selectStation(station)
        assertEquals(before, map.region.value.center)

        map.selectVehicle(bus("a", 25))
        assertNotEquals(before.latitude, map.region.value.center.latitude)

        map.pop()
        assertEquals(before, map.region.value.center)
    }

    @Test
    fun `a station on top lifts the sheet off the line's peek`() = runTest {
        val map = map()
        map.selectVehicle(bus("a", 25))
        map.sheetAnchorChanged(SheetAnchor.Peek)
        map.pushStation(station)
        assertEquals(SheetAnchor.Half, map.sheetAnchor)
    }

    @Test
    fun `a station peeks as the pill and back lands on the line's peek`() = runTest {
        val map = map()
        map.selectVehicle(bus("a", 25))
        map.linePeekHeightChanged(171.dp)
        map.pushStation(station)
        assertEquals(StationPeekHeight, map.peekHeight.value)

        map.sheetAnchorChanged(SheetAnchor.Peek)
        map.pop()
        assertEquals(SheetAnchor.Peek, map.sheetAnchor)
        assertEquals(171.dp, map.peekHeight.value)
    }

    /** The sheet keeps its shape as it slides away: closing from the pill
     *  leaves the peek and the anchor where they were. */
    @Test
    fun `closing from the pill keeps the sheet at the pill`() = runTest {
        val map = map()
        map.selectVehicle(bus("a", 25))
        map.linePeekHeightChanged(171.dp)
        map.pushStation(station)
        map.sheetAnchorChanged(SheetAnchor.Peek)

        map.close()
        assertEquals(StationPeekHeight, map.peekHeight.value)
        assertEquals(SheetAnchor.Peek, map.sheetAnchor)
    }

    /** A sheet rising from closed is carried to its anchor by the slide;
     *  growing there at the same time would read as a box opening up. */
    @Test
    fun `a sheet rising from closed snaps to its anchor and a push moves it`() = runTest {
        val map = map()
        map.openStation(station, StopViewOrigin.Search)
        assertEquals(SheetOpenRequest(SheetAnchor.Half, animated = false), map.sheetOpenRequests.first())

        map.sheetAnchorChanged(SheetAnchor.Peek)
        map.selectVehicle(bus("a", 25))
        assertEquals(SheetOpenRequest(SheetAnchor.Half, animated = true), map.sheetOpenRequests.first())
    }

    @Test
    fun `a station's pill sits on the system bar`() = runTest {
        val map = map()
        map.stationPeekHeightChanged(StationPeekHeight + 24.dp)
        map.openStation(station, StopViewOrigin.Search)
        assertEquals(StationPeekHeight + 24.dp, map.peekHeight.value)
    }

    // the app in the background

    @Test
    fun `an open station follows its feeds only while the app is in front`() = runTest {
        val map = map()
        map.openStation(station, StopViewOrigin.Search)
        runCurrent()
        assertEquals(1, feed(7).subscriptionCount.value)
        assertEquals(1, lines(7).subscriptionCount.value)

        started.value = false
        runCurrent()
        assertEquals(0, feed(7).subscriptionCount.value)
        assertEquals(0, lines(7).subscriptionCount.value)
        feed(7).value = setOf("a")
        runCurrent()
        assertTrue(map.state.value.stationVehicleIds.isEmpty())

        started.value = true
        runCurrent()
        assertEquals(1, feed(7).subscriptionCount.value)
        assertEquals(mapOf(7 to setOf("a")), map.state.value.stationVehicleIds)
    }

    @Test
    fun `coming back to the app keeps a station's rows until its feed answers`() = runTest {
        val map = map()
        val shown = mutableListOf<List<StationLine>?>()
        backgroundScope.launch { map.state.collect { shown += it.stationLines[7] } }
        map.openStation(station, StopViewOrigin.Search)
        runCurrent()
        val rows = listOf(stationLine(25))
        lines(7).value = rows
        runCurrent()

        started.value = false
        runCurrent()
        started.value = true
        runCurrent()
        assertEquals(rows, map.state.value.stationLines[7])
        assertEquals(listOf(null, rows), shown.distinct())
        assertEquals(listOf(rows), shown.dropWhile { it == null }.distinct())
    }

    @Test
    fun `a closed station stops following its lines`() = runTest {
        val map = map()
        map.openStation(station, StopViewOrigin.Search)
        runCurrent()
        lines(7).value = listOf(stationLine(25))
        runCurrent()
        map.close()
        runCurrent()
        assertTrue(map.state.value.stationLines.isEmpty())
        assertEquals(0, lines(7).subscriptionCount.value)
    }

    private fun stationLine(routeId: Int) = StationLine(
        tripId = "${routeId}_0",
        routeId = routeId,
        routeShortName = "$routeId",
        routeType = 3,
        headsign = "H",
        arrival = null,
        time = StationTimes.Time.Scheduled(Instant.EPOCH, exact = true),
        later = emptyList(),
        minutesAway = 0,
    )
}
