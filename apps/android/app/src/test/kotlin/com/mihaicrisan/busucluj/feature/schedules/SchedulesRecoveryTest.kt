package com.mihaicrisan.busucluj.feature.schedules

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import com.mihaicrisan.busucluj.data.FakeBackend
import com.mihaicrisan.busucluj.data.local.FavoriteRoute
import com.mihaicrisan.busucluj.data.local.FavoriteRouteDao
import com.mihaicrisan.busucluj.data.localRoute
import com.mihaicrisan.busucluj.data.localSchedule
import com.mihaicrisan.busucluj.data.model.ServiceClock
import com.mihaicrisan.busucluj.data.routeJson
import com.mihaicrisan.busucluj.data.scheduleJson
import dev.convex.android.ClientException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SchedulesRecoveryTest {
    private val day = "actions:getDaySchedules"
    private val line = "actions:getRouteSchedule"
    private val today = ServiceClock.now().day.raw
    private val store = ViewModelStore()

    @Before
    fun setUp() = Dispatchers.setMain(StandardTestDispatcher())

    @After
    fun tearDown() {
        store.clear()
        Dispatchers.resetMain()
    }

    private object NoFavorites : FavoriteRouteDao {
        override fun observeAll() = flowOf(emptyList<FavoriteRoute>())
        override suspend fun all() = emptyList<FavoriteRoute>()
        override suspend fun add(route: FavoriteRoute) = Unit
        override suspend fun remove(routeId: Int) = Unit
    }

    private fun TestScope.schedules(backend: FakeBackend): SchedulesViewModel {
        val vm = ViewModelProvider(store, SchedulesViewModel.factory(backend.repository, NoFavorites, flowOf(emptyList())))[SchedulesViewModel::class.java]
        backgroundScope.launch { vm.uiState.collect {} }
        return vm
    }

    private fun SchedulesViewModel.row(routeId: Int) =
        uiState.value.let { it.running + it.notRunning }.first { it.route.routeId == routeId }

    /** A backend whose routes are loaded, with the day timetable down. */
    private suspend fun TestScope.loadedBackend(): FakeBackend {
        val backend = FakeBackend(backgroundScope)
        backend.ffi.action("actions:getAllRoutes") { "[${routeJson(1)},${routeJson(2)}]" }
        backend.ffi.action(day) { throw ClientException.ServerException("down") }
        backend.ffi.action(line) { throw ClientException.ServerException("down") }
        backend.repository.recover()
        return backend
    }

    @Test
    fun `a failed day load loads on recovery without leaving the tab`() = runTest {
        val backend = loadedBackend()
        val vm = schedules(backend)
        vm.loadAll()
        runCurrent()
        assertFalse(vm.row(1).isLoaded)

        backend.ffi.action(day) { "[${scheduleJson("1", today)}]" }
        backend.repository.recover()
        runCurrent()
        assertTrue(vm.row(1).isLoaded)
        assertNotNull(vm.row(1).summary)
        assertTrue("lines missing from the day's rows don't run today", vm.row(2).isLoaded)
    }

    @Test
    fun `a row whose fallback failed with nothing cached stays unloaded, then loads on recovery`() = runTest {
        val backend = loadedBackend()
        val vm = schedules(backend)
        vm.load(localRoute(1))
        runCurrent()
        assertFalse(vm.row(1).isLoaded)

        backend.ffi.action(line) { "[${scheduleJson("1", today)}]" }
        backend.repository.recover()
        runCurrent()
        assertTrue(vm.row(1).isLoaded)
        assertNotNull(vm.row(1).summary)
    }

    @Test
    fun `a valid empty timetable is loaded, with no service`() = runTest {
        val backend = loadedBackend()
        backend.ffi.action(line) { "[]" }
        val vm = schedules(backend)
        vm.load(localRoute(1))
        runCurrent()
        assertTrue(vm.row(1).isLoaded)
        assertNull(vm.row(1).summary)
    }

    @Test
    fun `a stale cached timetable still shows when its refresh fails`() = runTest {
        val backend = loadedBackend()
        backend.scheduleDao.rows = listOf(localSchedule("1", today, cachedAt = 0))
        val vm = schedules(backend)
        vm.load(localRoute(1))
        runCurrent()
        assertTrue(vm.row(1).isLoaded)
        assertNotNull(vm.row(1).summary)
        assertEquals(1, backend.reported("route.schedule").size)
    }

    @Test
    fun `a row showing the cache retries its failed refresh, then stops fetching`() = runTest {
        val backend = loadedBackend()
        backend.scheduleDao.rows = listOf(localSchedule("1", today, cachedAt = 0))
        val vm = schedules(backend)
        vm.load(localRoute(1))
        runCurrent()
        assertTrue(vm.row(1).isLoaded)

        backend.ffi.action(line) { "[${scheduleJson("1", today)}]" }
        backend.repository.recover()
        runCurrent()
        vm.load(localRoute(1))
        runCurrent()
        assertEquals(2, backend.ffi.calls(line))
        assertEquals(listOf("05:30", "06:10"), backend.scheduleDao.rows.single().inDepartures)
    }

    @Test
    fun `an empty timetable replaces the cached one`() = runTest {
        val backend = loadedBackend()
        backend.scheduleDao.rows = listOf(localSchedule("1", today, cachedAt = 0))
        backend.ffi.action(line) { "[]" }
        val vm = schedules(backend)
        vm.load(localRoute(1))
        runCurrent()
        assertTrue(vm.row(1).isLoaded)
        assertNull(vm.row(1).summary)
        assertTrue(backend.scheduleDao.rows.isEmpty())
    }

    @Test
    fun `a day load that lands before the routes still covers them once they arrive`() = runTest {
        val backend = FakeBackend(backgroundScope)
        val routesGate = CompletableDeferred<Unit>()
        backend.ffi.action("actions:getAllRoutes") { routesGate.await(); "[${routeJson(1)}]" }
        backend.ffi.action(day) { "[${scheduleJson("1", today)}]" }
        backend.repository.start()
        val vm = schedules(backend)
        vm.loadAll()
        runCurrent()

        routesGate.complete(Unit)
        runCurrent()
        assertTrue(vm.row(1).isLoaded)
        assertNotNull(vm.row(1).summary)
    }

    @Test
    fun `a schedules row waits for the bulk load instead of fetching its own`() = runTest {
        val backend = loadedBackend()
        val dayGate = CompletableDeferred<Unit>()
        backend.ffi.action(day) { dayGate.await(); "[${scheduleJson("1", today)}]" }
        val vm = schedules(backend)
        vm.loadAll()
        vm.load(localRoute(1))
        runCurrent()

        dayGate.complete(Unit)
        runCurrent()
        assertTrue(vm.row(1).isLoaded)
        assertEquals(0, backend.ffi.calls(line))
        assertEquals(1, backend.ffi.calls(day))
    }

    @Test
    fun `every saved line shows while the day is still loading, on screen or not`() = runTest {
        val backend = loadedBackend()
        backend.scheduleDao.rows = listOf(localSchedule("1", today, cachedAt = 0), localSchedule("2", today, cachedAt = 0))
        backend.ffi.action(day) { CompletableDeferred<String>().await() }
        val vm = schedules(backend)
        vm.loadAll()
        runCurrent()
        assertNotNull(vm.row(1).summary)
        assertNotNull(vm.row(2).summary)
    }

    @Test
    fun `a saved line missing from the day's answer no longer runs`() = runTest {
        val backend = loadedBackend()
        backend.scheduleDao.rows = listOf(localSchedule("1", today, cachedAt = 0))
        val dayGate = CompletableDeferred<Unit>()
        backend.ffi.action(day) { dayGate.await(); "[${scheduleJson("2", today)}]" }
        val vm = schedules(backend)
        vm.loadAll()
        runCurrent()
        assertNotNull(vm.row(1).summary)

        dayGate.complete(Unit)
        runCurrent()
        assertTrue(vm.row(1).isLoaded)
        assertNull(vm.row(1).summary)
        assertNotNull(vm.row(2).summary)
    }

    @Test
    fun `a failed row fetch frees its slot for the next try`() = runTest {
        val backend = loadedBackend()
        val vm = schedules(backend)
        vm.load(localRoute(1))
        runCurrent()
        vm.load(localRoute(1))
        runCurrent()
        assertEquals(2, backend.ffi.calls(line))
    }
}
