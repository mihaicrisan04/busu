package com.mihaicrisan.busucluj.feature.search

import androidx.lifecycle.ViewModelStore
import com.mihaicrisan.busucluj.data.FakeBackend
import com.mihaicrisan.busucluj.data.stopJson
import com.mihaicrisan.busucluj.data.stopRoutesJson
import dev.convex.android.ClientException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class StationSearchViewModelTest {
    private val store = ViewModelStore()

    @Before
    fun setUp() = Dispatchers.setMain(StandardTestDispatcher())

    @After
    fun tearDown() {
        store.clear()
        Dispatchers.resetMain()
    }

    private fun TestScope.search(backend: FakeBackend) =
        StationSearchViewModel(backend.repository, StandardTestDispatcher(testScheduler)).also { store.put("search", it) }

    private fun TestScope.backend() = FakeBackend(backgroundScope).apply {
        ffi.action("actions:getAllRoutes") { "[]" }
        ffi.action("actions:getAllStops") { "[${stopJson(2)},${stopJson(1)}]" }
        ffi.action("actions:getStopRoutes") { stopRoutesJson(listOf(1, 2)) }
    }

    @Test
    fun `there is no list to search until the stops are in and indexed`() = runTest {
        val backend = backend()
        val stops = CompletableDeferred<String>()
        backend.ffi.action("actions:getAllStops") { stops.await() }
        val vm = search(backend)
        backgroundScope.launch { vm.stations.collect {} }
        backgroundScope.launch { backend.repository.recover() }
        runCurrent()
        assertNull(vm.stations.value)

        stops.complete("[${stopJson(2)},${stopJson(1)}]")
        runCurrent()
        assertEquals(listOf(1, 2), vm.stations.value?.results?.map { it.stop.stopId })
    }

    @Test
    fun `stations show before their lines, then with them`() = runTest {
        val backend = backend()
        val lines = CompletableDeferred<String>()
        backend.ffi.action("actions:getStopRoutes") { lines.await() }
        backend.repository.recover()
        val vm = search(backend)
        backgroundScope.launch { vm.stations.collect {} }
        runCurrent()
        assertEquals(2, vm.stations.value?.results?.size)
        assertNull(vm.stations.value?.lines)

        lines.complete(stopRoutesJson(listOf(1, 2)))
        runCurrent()
        assertNotNull(vm.stations.value?.lines)
        assertEquals(vm.stations.value?.lines?.get(1), vm.stations.value?.results?.first()?.lines)
    }

    @Test
    fun `coming back to Search has the list at once and folds no name again`() = runTest {
        val backend = backend()
        backend.repository.recover()
        val vm = search(backend)
        val shown = backgroundScope.launch { vm.stations.collect {} }
        runCurrent()
        val first = vm.stations.value!!.results.first().folded
        shown.cancel()
        runCurrent()
        assertNotNull(vm.stations.value)

        backgroundScope.launch { vm.stations.collect {} }
        runCurrent()
        assertSame(first, vm.stations.value!!.results.first().folded)
    }

    @Test
    fun `a failed line lookup is asked again when Search shows again`() = runTest {
        val backend = backend()
        backend.ffi.action("actions:getStopRoutes") { throw ClientException.ServerException("down") }
        backend.repository.recover()
        val vm = search(backend)
        val shown = backgroundScope.launch { vm.stations.collect {} }
        runCurrent()
        assertEquals(emptyMap<Int, Any>(), vm.stations.value?.lines)
        assertEquals(2, vm.stations.value?.results?.size)

        shown.cancel()
        backend.ffi.action("actions:getStopRoutes") { stopRoutesJson(listOf(1, 2)) }
        runCurrent()
        backgroundScope.launch { vm.stations.collect {} }
        runCurrent()
        assertEquals(setOf(1, 2), vm.stations.value?.lines?.keys)
    }
}
