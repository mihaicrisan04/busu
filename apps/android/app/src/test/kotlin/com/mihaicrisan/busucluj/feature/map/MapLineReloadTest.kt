package com.mihaicrisan.busucluj.feature.map

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.mihaicrisan.busucluj.data.FakeBackend
import com.mihaicrisan.busucluj.data.bundleJson
import com.mihaicrisan.busucluj.data.convex.dto.Vehicle
import com.mihaicrisan.busucluj.data.localRoute
import com.mihaicrisan.busucluj.data.scheduleJson
import com.mihaicrisan.busucluj.data.stopRouteIdsJson
import com.mihaicrisan.busucluj.data.stopRoutesJson
import com.mihaicrisan.busucluj.data.tripShapeJson
import com.mihaicrisan.busucluj.telemetry.AnalyticsEvent.LineViewOrigin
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** A line already drawn on the map stays drawn while it loads again. */
@OptIn(ExperimentalCoroutinesApi::class)
class MapLineReloadTest {
    private val store = ViewModelStore()

    @Before
    fun setUp() = Dispatchers.setMain(StandardTestDispatcher())

    @After
    fun tearDown() {
        store.clear()
        Dispatchers.resetMain()
    }

    private fun TestScope.map(): MapViewModel {
        val backend = FakeBackend(backgroundScope)
        backend.ffi.action("actions:getRouteBundle") { args ->
            val routeId = args.getValue("routeId").toDouble().toInt()
            val shapes = (0..1).map { tripShapeJson(routeId, it, shapeId = "${routeId}_$it", points = 3) }
            bundleJson(routeId, activeDirection = 0, stopIds = listOf(10, 11), shapes = shapes)
        }
        backend.ffi.action("actions:getRouteSchedule") { "[${scheduleJson("1", "lv")}]" }
        backend.ffi.action("actions:getStopRouteIds") { stopRouteIdsJson(listOf(10, 11)) }
        backend.ffi.action("actions:getStopRoutes") { stopRoutesJson(listOf(10, 11)) }
        return ViewModelProvider(
            store,
            viewModelFactory { initializer { MapViewModel(backend.repository, linesOnMap = flowOf(false), openOnLockScreen = {}) } },
        )[MapViewModel::class.java]
    }

    private fun bus(id: String, line: Int, direction: Int = 0) = Vehicle(
        id = id,
        latitude = 46.77,
        longitude = 23.59,
        routeId = line,
        tripId = "trip-$direction",
        routeShortName = "$line",
        routeType = 3,
    )

    private val MapViewModel.drawnPoints get() = state.value.shownShapes.map { it.coordinates.size }
    private val MapViewModel.drawnDirection get() = state.value.shownShapes.single { it.isActive }.directionId

    @Test
    fun `another bus of the open line keeps its route drawn while it reloads`() = runTest {
        val map = map()
        map.selectVehicle(bus("a", line = 1))
        runCurrent()
        assertEquals(listOf(3, 3), map.drawnPoints)

        map.selectVehicle(bus("b", line = 1))
        assertEquals(listOf(3, 3), map.drawnPoints)
        runCurrent()
        assertEquals(listOf(3, 3), map.drawnPoints)
    }

    @Test
    fun `a line opened again keeps its route drawn while it reloads`() = runTest {
        val map = map()
        map.selectVehicle(bus("a", line = 1))
        runCurrent()
        map.close()

        map.selectVehicle(bus("a", line = 1))
        assertEquals(listOf(3, 3), map.drawnPoints)
    }

    @Test
    fun `a bus running the other way has its own direction drawn right away`() = runTest {
        val map = map()
        map.selectVehicle(bus("a", line = 1))
        runCurrent()
        assertEquals(0, map.drawnDirection)

        map.selectVehicle(bus("b", line = 1, direction = 1))
        assertEquals(1, map.drawnDirection)
    }

    @Test
    fun `the line opened on its other direction has that one drawn right away`() = runTest {
        val map = map()
        map.selectVehicle(bus("a", line = 1))
        runCurrent()

        map.openLine(localRoute(1), LineViewOrigin.Search, direction = 1)
        assertEquals(1, map.drawnDirection)
    }

    @Test
    fun `another line starts with nothing drawn`() = runTest {
        val map = map()
        map.selectVehicle(bus("a", line = 1))
        runCurrent()

        map.selectVehicle(bus("c", line = 2))
        assertTrue(map.drawnPoints.isEmpty())
    }
}
