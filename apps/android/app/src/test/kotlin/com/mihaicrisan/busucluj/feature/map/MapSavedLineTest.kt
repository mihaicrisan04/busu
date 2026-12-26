package com.mihaicrisan.busucluj.feature.map

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.mihaicrisan.busucluj.data.FakeBackend
import com.mihaicrisan.busucluj.data.bundleJson
import com.mihaicrisan.busucluj.data.convex.dto.Vehicle
import com.mihaicrisan.busucluj.data.localRoute
import com.mihaicrisan.busucluj.data.model.Coordinate
import com.mihaicrisan.busucluj.data.routeJson
import com.mihaicrisan.busucluj.data.scheduleJson
import com.mihaicrisan.busucluj.data.stopRoutesJson
import com.mihaicrisan.busucluj.data.tripShapeJson
import com.mihaicrisan.busucluj.map.MapRegion
import com.mihaicrisan.busucluj.telemetry.AnalyticsEvent.LineViewOrigin
import dev.convex.android.ClientException
import java.io.File
import kotlinx.coroutines.CompletableDeferred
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** A line opened before shows from the phone, then the current one takes its place whole. */
@OptIn(ExperimentalCoroutinesApi::class)
class MapSavedLineTest {
    private val store = ViewModelStore()

    @Before
    fun setUp() = Dispatchers.setMain(StandardTestDispatcher())

    @After
    fun tearDown() {
        store.clear()
        Dispatchers.resetMain()
    }

    /** What the backend runs now: how many points a route has, and the first stop of direction 0. */
    private var points = 3
    private var firstStop = 10

    /** Held or failing answers, by direction. */
    private var before: suspend (direction: Int) -> Unit = {}

    private fun TestScope.backend() = FakeBackend(backgroundScope).also { backend ->
        backend.ffi.action("actions:getRouteBundle") { args ->
            val direction = args["tripId"]?.trim('"')?.last()?.digitToInt() ?: 0
            before(direction)
            val withPoints = args["includeShapes"] != "false"
            val shapes = (0..1).map { tripShapeJson(1, it, shapeId = "1_$it", points = if (withPoints) points else 0) }
            bundleJson(1, activeDirection = direction, stopIds = listOf(firstStop + direction), shapes = shapes)
        }
        backend.ffi.action("actions:getRouteSchedule") { "[${scheduleJson("1", "lv")}]" }
        backend.ffi.action("actions:getStopRoutes") { stopRoutesJson(listOf(10, 11)) }
    }

    /** A map of its own, as after a relaunch: only what's on the phone is left. */
    private fun relaunched(backend: FakeBackend): MapViewModel {
        store.clear()
        return ViewModelProvider(
            store,
            viewModelFactory { initializer { MapViewModel(backend.repository, linesOnMap = flowOf(false), openOnLockScreen = {}) } },
        )[MapViewModel::class.java]
    }

    private fun TestScope.openedBefore(): Pair<FakeBackend, MapViewModel> {
        val backend = backend()
        relaunched(backend).openLine(localRoute(1), LineViewOrigin.Search)
        runCurrent()
        return backend to relaunched(backend)
    }

    private fun bus(tripId: String) = Vehicle(
        id = "v",
        latitude = 46.77,
        longitude = 23.59,
        routeId = 1,
        tripId = tripId,
        routeShortName = "1",
        routeType = 3,
    )

    private val MapViewModel.drawn get() = state.value.shownShapes.map { it.coordinates.size }
    private val MapViewModel.listed get() = state.value.shownStops.map { it.stopId }
    private val down = ClientException.ServerException("down")

    @Test
    fun `a line opened before shows without the network and stays when it fails`() = runTest {
        val (backend, vm) = openedBefore()
        before = { throw down }
        vm.openLine(localRoute(1), LineViewOrigin.Search)
        runCurrent()
        assertEquals(listOf(3, 3), vm.drawn)
        assertEquals(listOf(10), vm.listed)
        vm.selectDirection(1)
        assertEquals(listOf(11), vm.listed)
        assertTrue(vm.state.value.details.lineFailed)

        // back online it corrects itself, on the direction the rider picked
        before = {}
        points = 4
        firstStop = 20
        backend.repository.recover()
        runCurrent()
        assertEquals(listOf(4, 4), vm.drawn)
        assertEquals(listOf(21), vm.listed)
        assertEquals(1, vm.state.value.shownShapes.single { it.isActive }.directionId)
    }

    @Test
    fun `a changed line replaces the saved one all at once`() = runTest {
        val (backend, vm) = openedBefore()
        val other = CompletableDeferred<Unit>()
        before = { direction -> if (direction == 1) other.await() }
        points = 4
        firstStop = 20
        vm.openLine(localRoute(1), LineViewOrigin.Search)
        runCurrent()
        // one direction in: still the old route with the old stops
        assertEquals(listOf(3, 3), vm.drawn)
        assertEquals(listOf(10), vm.listed)

        other.complete(Unit)
        runCurrent()
        assertEquals(listOf(4, 4), vm.drawn)
        assertEquals(listOf(20), vm.listed)

        // the next opening starts from the new line, and so does a station's route
        assertEquals(listOf(21), backend.repository.savedLine(1)?.directionStops?.get(1)?.map { it.stopId })
        assertEquals(4, backend.sync.getCachedShape("1_0").size)
    }

    @Test
    fun `a tapped bus shows its own direction of the saved line`() = runTest {
        val (_, vm) = openedBefore()
        before = { throw down }
        vm.selectVehicle(bus("trip-1"))
        runCurrent()
        assertEquals(listOf(11), vm.listed)
        assertEquals(setOf(1), vm.state.value.details.directionStops.keys)
        assertEquals(1, vm.state.value.shownShapes.single { it.isActive }.directionId)
    }

    @Test
    fun `a bus on a trip the saved line lacks waits for the current line`() = runTest {
        val (_, vm) = openedBefore()
        before = { throw down }
        vm.selectVehicle(bus("trip-5"))
        runCurrent()
        assertNull(vm.state.value.details.bundle)
        assertTrue(vm.drawn.isEmpty())
    }

    @Test
    fun `an unreadable saved line loads like one never opened, and is saved again`() = runTest {
        val (backend, vm) = openedBefore()
        val file = File(backend.linesDirectory, "1.json")
        val whole = file.readText()
        for (broken in listOf("", "invalid", whole.take(whole.length / 2), """{"version":9}""", whole.replace("tripHeadsign", "headsign"))) {
            file.writeText(broken)
            assertNull(backend.repository.savedLine(1))
        }
        vm.openLine(localRoute(1), LineViewOrigin.Search)
        runCurrent()
        assertEquals(listOf(3, 3), vm.drawn)
        assertEquals(listOf(10), vm.listed)
        assertEquals(whole, file.readText())
    }

    @Test
    fun `an unchanged line is not written again`() = runTest {
        val (backend, vm) = openedBefore()
        val file = File(backend.linesDirectory, "1.json")
        file.setLastModified(1_000)
        vm.openLine(localRoute(1), LineViewOrigin.Search)
        runCurrent()
        assertEquals(1_000, file.lastModified())
    }

    @Test
    fun `a line without a route is not saved`() = runTest {
        points = 0
        val (backend, _) = openedBefore()
        assertNull(backend.repository.savedLine(1))
    }

    @Test
    fun `an answer without trips keeps the saved line and counts as failed`() = runTest {
        val (backend, vm) = openedBefore()
        backend.ffi.action("actions:getRouteBundle") { """{"route":${routeJson(1)},"trips":[],"shapes":[],"stops":[]}""" }
        vm.openLine(localRoute(1), LineViewOrigin.Search)
        runCurrent()
        assertEquals(listOf(3, 3), vm.drawn)
        assertEquals(listOf(10), vm.listed)
        assertTrue(vm.state.value.details.lineFailed)
    }

    @Test
    fun `a line picked again during its refresh is framed again`() = runTest {
        val (_, vm) = openedBefore()
        val held = CompletableDeferred<Unit>()
        before = { held.await() }
        vm.openLine(localRoute(1), LineViewOrigin.Search)
        runCurrent()
        vm.onRegionChange(MapRegion(Coordinate(40.0, 20.0), 1.0, 1.0))
        vm.onCenterHandled()

        vm.openLine(localRoute(1), LineViewOrigin.Search)
        runCurrent()
        assertTrue(vm.shouldCenter.value)
        held.complete(Unit)
    }

    @Test
    fun `the map settling before it centers doesn't lose the line's frame`() = runTest {
        val (_, vm) = openedBefore()
        vm.openLine(localRoute(1), LineViewOrigin.Search)
        runCurrent()
        val frame = vm.region.value
        val elsewhere = MapRegion(Coordinate(40.0, 20.0), 1.0, 1.0)

        vm.onRegionChange(elsewhere)
        assertEquals(frame, vm.region.value)

        vm.onCenterHandled()
        vm.onRegionChange(elsewhere)
        assertEquals(elsewhere, vm.region.value)
    }
}
