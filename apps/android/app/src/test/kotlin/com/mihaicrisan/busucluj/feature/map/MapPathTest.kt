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
import com.mihaicrisan.busucluj.feature.map.sheet.SheetAnchor
import com.mihaicrisan.busucluj.feature.map.sheet.StationPeekHeight
import com.mihaicrisan.busucluj.telemetry.AnalyticsEvent.LineViewOrigin
import com.mihaicrisan.busucluj.telemetry.AnalyticsEvent.StopViewOrigin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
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

    private fun TestScope.map(): MapViewModel {
        val backend = FakeBackend(backgroundScope)
        return ViewModelProvider(
            store,
            viewModelFactory { initializer { MapViewModel(backend.repository, ::feed) } },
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
}
