package com.mihaicrisan.busucluj.feature.map

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.mihaicrisan.busucluj.data.FakeBackend
import com.mihaicrisan.busucluj.data.convex.dto.PlainStop
import com.mihaicrisan.busucluj.data.convex.dto.Vehicle
import com.mihaicrisan.busucluj.data.localRoute
import com.mihaicrisan.busucluj.telemetry.AnalyticsEvent
import com.mihaicrisan.busucluj.telemetry.AnalyticsEvent.LineViewOrigin
import com.mihaicrisan.busucluj.telemetry.AnalyticsEvent.StopViewOrigin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test

/** Every way into the map's sheet counts once per screen opened, with where it
 *  came from, and a station opened goes on the lock screen just as often. */
@OptIn(ExperimentalCoroutinesApi::class)
class MapOriginTest {
    private val store = ViewModelStore()
    private val tracked = mutableListOf<AnalyticsEvent>()

    /** The stations put on the lock screen, in order. */
    private val onLockScreen = mutableListOf<Int>()

    @Before
    fun setUp() = Dispatchers.setMain(StandardTestDispatcher())

    @After
    fun tearDown() {
        store.clear()
        Dispatchers.resetMain()
    }

    private val station = PlainStop(id = "", stopId = 7, stopName = "Memorandumului", stopLat = 46.77, stopLon = 23.58)
    private val otherStation = PlainStop(id = "", stopId = 9, stopName = "Piața Unirii", stopLat = 46.769, stopLon = 23.59)

    private fun bus(id: String, line: Int) =
        Vehicle(id = id, latitude = 46.78, longitude = 23.6, routeId = line, routeShortName = "$line", routeType = 3)

    private fun TestScope.map(): MapViewModel {
        val backend = FakeBackend(backgroundScope)
        return ViewModelProvider(
            store,
            viewModelFactory {
                initializer {
                    MapViewModel(backend.repository, linesOnMap = flowOf(false), openOnLockScreen = { onLockScreen += it.stopId }, track = tracked::add)
                }
            },
        )[MapViewModel::class.java]
    }

    private fun lines() = tracked.filter { it.name == "line_viewed" }.map { it.properties }

    private fun stops() = tracked.filter { it.name == "stop_viewed" }.map { it.properties["from"] }

    private fun line(name: String, from: LineViewOrigin, liveBus: Boolean) =
        mapOf("line" to name, "from" to from.value, "live_bus" to liveBus)

    @Test
    fun `a line counts once however many of its buses are picked or screens come off it`() = runTest {
        val map = map()
        map.selectVehicle(bus("a", 25))
        map.selectVehicle(bus("b", 25))
        map.pushStation(station)
        map.pop()
        assertEquals(listOf(line("25", LineViewOrigin.Map, liveBus = true)), lines())
    }

    @Test
    fun `lines from Schedules and Search count with their tab`() = runTest {
        val map = map()
        map.openLine(localRoute(30), LineViewOrigin.Schedules, direction = 1)
        map.openLine(localRoute(31), LineViewOrigin.Search)
        map.selectVehicle(bus("c", 30))
        assertEquals(
            listOf(
                line("30", LineViewOrigin.Schedules, liveBus = false),
                line("31", LineViewOrigin.Search, liveBus = false),
                line("30", LineViewOrigin.Map, liveBus = true),
            ),
            lines(),
        )
    }

    @Test
    fun `stations count with where they were opened from`() = runTest {
        val map = map()
        map.openStation(station, StopViewOrigin.Search)
        map.openStation(otherStation, StopViewOrigin.Favorites)
        map.openStation(station, StopViewOrigin.Widget)
        map.selectStation(otherStation)
        map.selectVehicle(bus("a", 25))
        map.pushStation(station)
        assertEquals(
            listOf("search", "favorites", "widget", "map_station", "line"),
            stops(),
        )
    }

    @Test
    fun `a station already open isn't counted again`() = runTest {
        val map = map()
        map.openStation(station, StopViewOrigin.Widget)
        map.openStation(station, StopViewOrigin.Widget)
        assertEquals(listOf("widget"), stops())
    }

    @Test
    fun `a station goes on the lock screen once per screen, not on every return to it`() = runTest {
        val map = map()
        listOf(
            { map.openStation(station, StopViewOrigin.Search) },
            { map.selectVehicle(bus("a", 25)) },
            { map.pop() },
            { map.openStation(station, StopViewOrigin.Search) },
            { map.selectStation(otherStation) },
            { map.close() },
            { map.openStation(station, StopViewOrigin.Favorites) },
        ).forEach { step ->
            step()
            runCurrent()
        }
        assertEquals(listOf(7, 9, 7), onLockScreen)
    }

    @Test
    fun `pins tapped in quick succession put only the last station on the lock screen`() = runTest {
        val map = map()
        map.selectStation(station)
        map.selectStation(otherStation)
        runCurrent()
        assertEquals(listOf(9), onLockScreen)
    }

    /** A starred station opened before the stops load sits nowhere; its own pin
     *  tapped once they do only places it. */
    @Test
    fun `a starred station located by its own pin counts once`() = runTest {
        val map = map()
        val starred = PlainStop.unlocated(station.stopId, station.stopName)
        assertFalse(starred.isLocated)
        map.openStation(starred, StopViewOrigin.Favorites)
        map.selectStation(station)
        runCurrent()
        assertEquals(listOf(MapDestination.Station(station)), map.state.value.path)
        assertEquals(listOf("favorites"), stops())
        assertEquals(listOf(7), onLockScreen)
    }
}
