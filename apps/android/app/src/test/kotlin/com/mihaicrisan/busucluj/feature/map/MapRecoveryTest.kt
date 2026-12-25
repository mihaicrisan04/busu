package com.mihaicrisan.busucluj.feature.map

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.mihaicrisan.busucluj.data.FakeBackend
import com.mihaicrisan.busucluj.data.bundleJson
import com.mihaicrisan.busucluj.data.convex.dto.Vehicle
import com.mihaicrisan.busucluj.data.local.ShapeCacheMetadata
import com.mihaicrisan.busucluj.data.localRoute
import com.mihaicrisan.busucluj.data.localSchedule
import com.mihaicrisan.busucluj.data.scheduleJson
import com.mihaicrisan.busucluj.data.stopIds
import com.mihaicrisan.busucluj.data.stopRouteIdsJson
import com.mihaicrisan.busucluj.data.stopRoutesJson
import com.mihaicrisan.busucluj.data.tripShapeJson
import com.mihaicrisan.busucluj.telemetry.AnalyticsEvent.LineViewOrigin
import dev.convex.android.ClientException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MapRecoveryTest {
    private val bundles = "actions:getRouteBundle"
    private val store = ViewModelStore()

    @Before
    fun setUp() = Dispatchers.setMain(StandardTestDispatcher())

    @After
    fun tearDown() {
        store.clear()
        Dispatchers.resetMain()
    }

    private val down = ClientException.ServerException("down")

    /** Every part of a line answers unless its switch says it's down. */
    private class Outage {
        var bundle = false
        var otherDirection = false
        var schedule = false
        var connections = false
    }

    private fun TestScope.mapOver(outage: Outage): Pair<FakeBackend, MapViewModel> {
        val backend = FakeBackend(backgroundScope)
        backend.ffi.action(bundles) { args ->
            val routeId = args.getValue("routeId").toDouble().toInt()
            when (val trip = args["tripId"]) {
                null -> if (outage.bundle) throw down else bundleJson(routeId, activeDirection = 0, stopIds = listOf(10, 11))
                else -> {
                    val direction = trip.trim('"').removePrefix("trip-").toInt()
                    if (direction == 1 && outage.otherDirection) throw down
                    bundleJson(routeId, activeDirection = direction, stopIds = listOf(20 + direction))
                }
            }
        }
        backend.ffi.action("actions:getRouteSchedule") { if (outage.schedule) throw down else "[${scheduleJson("1", "lv")}]" }
        backend.ffi.action("actions:getStopRouteIds") { args ->
            if (outage.connections) throw down
            stopRouteIdsJson(args.stopIds())
        }
        backend.ffi.action("actions:getStopRoutes") { args -> stopRoutesJson(args.stopIds()) }
        val vm = ViewModelProvider(store, viewModelFactory { initializer { MapViewModel(backend.repository, linesOnMap = flowOf(false), openOnLockScreen = {}) } })[MapViewModel::class.java]
        return backend to vm
    }

    private fun FakeBackend.initialBundleCalls() = ffi.callArgs.count { it.first == bundles && "tripId" !in it.second }

    private fun vehicle(routeId: Int) = Vehicle(
        id = "v$routeId",
        latitude = 46.77,
        longitude = 23.59,
        routeId = routeId,
        tripId = "trip-0",
        routeShortName = "$routeId",
        routeType = 3,
    )

    @Test
    fun `a failed bundle loads on recovery`() = runTest {
        val outage = Outage().apply { bundle = true }
        val (backend, vm) = mapOver(outage)
        vm.openLine(localRoute(1), LineViewOrigin.Search)
        runCurrent()
        assertNull(vm.state.value.details.bundle)

        outage.bundle = false
        backend.repository.recover()
        runCurrent()
        assertNotNull(vm.state.value.details.bundle)
        assertEquals(listOf(10, 11), vm.state.value.details.stops.map { it.stopId })
        assertEquals(false, vm.state.value.details.isLoading)
    }

    @Test
    fun `a failed other direction retries alone, keeping what loaded`() = runTest {
        val outage = Outage().apply { otherDirection = true }
        val (backend, vm) = mapOver(outage)
        vm.openLine(localRoute(1), LineViewOrigin.Search)
        runCurrent()
        assertEquals(setOf(0), vm.state.value.details.directionStops.keys)

        outage.otherDirection = false
        backend.repository.recover()
        runCurrent()
        assertEquals(setOf(0, 1), vm.state.value.details.directionStops.keys)
        assertEquals(1, backend.initialBundleCalls())
        assertTrue("connections cover the new direction", 21 in vm.state.value.details.stopRoutes)
    }

    @Test
    fun `a failed timetable retries alone`() = runTest {
        val outage = Outage().apply { schedule = true }
        val (backend, vm) = mapOver(outage)
        vm.openLine(localRoute(1), LineViewOrigin.Search)
        runCurrent()
        assertTrue(vm.state.value.details.schedule.isEmpty())
        assertNotNull(vm.state.value.details.bundle)

        outage.schedule = false
        backend.repository.recover()
        runCurrent()
        assertEquals(1, vm.state.value.details.schedule.size)
        assertEquals(1, backend.initialBundleCalls())
    }

    @Test
    fun `a cached timetable stays on screen while a failed refresh is retried`() = runTest {
        val outage = Outage().apply { schedule = true }
        val (backend, vm) = mapOver(outage)
        backend.scheduleDao.rows = listOf(localSchedule("1", "lv", cachedAt = 0))
        vm.openLine(localRoute(1), LineViewOrigin.Search)
        runCurrent()
        assertEquals(listOf("05:45"), vm.state.value.details.schedule.single().inDepartures)

        outage.schedule = false
        backend.repository.recover()
        runCurrent()
        assertEquals(listOf("05:30", "06:10"), vm.state.value.details.schedule.single().inDepartures)
    }

    @Test
    fun `a failed shape refetch draws the polylines on recovery, keeping what loaded`() = runTest {
        val (backend, vm) = mapOver(Outage())
        // the guessed shape ids are cached and fresh, but the line now runs on shapes the cache lacks
        listOf("1_0", "1_1").forEach { backend.shapeDao.metadata[it] = ShapeCacheMetadata(it, backend.now, pointCount = 3) }
        var shapesDown = true
        backend.ffi.action(bundles) { args ->
            val withPoints = args.getValue("includeShapes") == "true"
            if (withPoints && shapesDown) throw down
            val shapes = (0..1).map { tripShapeJson(1, it, shapeId = "1_${it}b", points = if (withPoints) 3 else 0) }
            bundleJson(1, activeDirection = 0, stopIds = listOf(10, 11), shapes = shapes)
        }
        vm.openLine(localRoute(1), LineViewOrigin.Search)
        runCurrent()
        vm.selectDirection(1)
        assertEquals(listOf(10, 11), vm.state.value.details.stops.map { it.stopId })
        assertEquals(listOf(0, 0), vm.state.value.details.shapes.map { it.coordinates.size })

        shapesDown = false
        val calls = backend.ffi.callArgs.size
        backend.repository.recover()
        runCurrent()
        val shapes = vm.state.value.details.shapes
        assertEquals(listOf(3, 3), shapes.map { it.coordinates.size })
        assertEquals("the direction on show stays", 1, shapes.single { it.isActive }.directionId)
        assertEquals(listOf(10, 11), vm.state.value.details.stops.map { it.stopId })
        val bundleCalls = backend.ffi.callArgs.drop(calls).filter { it.first == bundles }
        assertEquals(listOf("true"), bundleCalls.map { it.second.getValue("includeShapes") })
    }

    @Test
    fun `failed connections retry alone`() = runTest {
        val outage = Outage().apply { connections = true }
        val (backend, vm) = mapOver(outage)
        vm.openLine(localRoute(1), LineViewOrigin.Search)
        runCurrent()
        assertTrue(vm.state.value.details.stopRoutes.isEmpty())

        outage.connections = false
        backend.repository.recover()
        runCurrent()
        assertTrue(10 in vm.state.value.details.stopRoutes)
        assertEquals(1, backend.initialBundleCalls())
    }

    @Test
    fun `nothing that loaded is fetched again on recovery`() = runTest {
        val (backend, vm) = mapOver(Outage())
        vm.openLine(localRoute(1), LineViewOrigin.Search)
        runCurrent()
        val calls = backend.ffi.callArgs.size
        backend.repository.recover()
        runCurrent()
        val afterRecovery = backend.ffi.callArgs.drop(calls).map { it.first }
        assertEquals(listOf("actions:getAllStops", "actions:getAllRoutes").sorted(), afterRecovery.sorted())
    }

    @Test
    fun `a recovery during a load leaves it running instead of starting another`() = runTest {
        val (backend, vm) = mapOver(Outage())
        val gate = CompletableDeferred<Unit>()
        backend.ffi.action(bundles) { gate.await(); bundleJson(1, activeDirection = 0, stopIds = listOf(10)) }
        vm.openLine(localRoute(1), LineViewOrigin.Search)
        runCurrent()
        backend.repository.recover()
        runCurrent()
        assertEquals(1, backend.initialBundleCalls())

        gate.complete(Unit)
        runCurrent()
        assertNotNull(vm.state.value.details.bundle)
        assertEquals(1, backend.initialBundleCalls())
    }

    @Test
    fun `a late answer for a replaced selection never lands on the new one`() = runTest {
        val (backend, vm) = mapOver(Outage())
        val lateA = CompletableDeferred<Unit>()
        backend.ffi.action(bundles) { args ->
            val routeId = args.getValue("routeId").toDouble().toInt()
            // route 1's answer ignores the cancellation and arrives after route 2's
            if (routeId == 1) withContext(NonCancellable) { lateA.await() }
            bundleJson(routeId, activeDirection = 0, stopIds = listOf(routeId * 100))
        }
        vm.selectVehicle(vehicle(1))
        runCurrent()
        vm.openLine(localRoute(2), LineViewOrigin.Search)
        runCurrent()
        lateA.complete(Unit)
        runCurrent()
        assertEquals(2, vm.state.value.details.bundle?.route?.routeId)
        assertEquals(listOf(200), vm.state.value.details.stops.map { it.stopId })
    }

    @Test
    fun `a line opened on its return direction draws those stops once they load`() = runTest {
        val (backend, vm) = mapOver(Outage())
        val returnTrip = CompletableDeferred<Unit>()
        backend.ffi.action(bundles) { args ->
            if (args["tripId"] == null) {
                bundleJson(1, activeDirection = 0, stopIds = listOf(10, 11))
            } else {
                returnTrip.await()
                bundleJson(1, activeDirection = 1, stopIds = listOf(21))
            }
        }
        vm.openLine(localRoute(1), LineViewOrigin.Schedules, direction = 1)
        assertEquals(1, vm.state.value.details.direction)
        runCurrent()
        // the bundle leads with direction 0: none of its stops are drawn
        assertNotNull(vm.state.value.details.bundle)
        assertEquals(1, vm.state.value.details.direction)
        assertTrue(vm.state.value.details.stops.isEmpty())
        assertEquals(setOf("trip-1"), vm.state.value.activeDirectionTripIds)

        returnTrip.complete(Unit)
        runCurrent()
        assertEquals(listOf(21), vm.state.value.details.stops.map { it.stopId })

        vm.selectDirection(0)
        assertEquals(listOf(10, 11), vm.state.value.details.stops.map { it.stopId })
        assertEquals(setOf("trip-0"), vm.state.value.activeDirectionTripIds)
    }

    @Test
    fun `a line opened without a direction follows its bundle`() = runTest {
        val (_, vm) = mapOver(Outage())
        vm.openLine(localRoute(1), LineViewOrigin.Search)
        runCurrent()
        assertEquals(false, vm.state.value.details.isLoading)
        assertEquals(0, vm.state.value.details.direction)
        assertEquals(listOf(10, 11), vm.state.value.details.stops.map { it.stopId })
    }
}
