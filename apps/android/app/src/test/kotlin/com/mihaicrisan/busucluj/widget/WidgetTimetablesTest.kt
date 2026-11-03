package com.mihaicrisan.busucluj.widget

import com.mihaicrisan.busucluj.data.FakeBackend
import com.mihaicrisan.busucluj.data.local.FavoriteRoute
import com.mihaicrisan.busucluj.data.local.FavoriteRouteDao
import com.mihaicrisan.busucluj.data.model.ServiceDay
import com.mihaicrisan.busucluj.data.scheduleJson
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetTimetablesTest {
    private val day = "actions:getDaySchedules"

    private object NoFavorites : FavoriteRouteDao {
        override fun observeAll() = flowOf(emptyList<FavoriteRoute>())
        override suspend fun all() = emptyList<FavoriteRoute>()
        override suspend fun add(route: FavoriteRoute) = Unit
        override suspend fun remove(routeId: Int) = Unit
    }

    private data class Setup(val backend: FakeBackend, val timetables: WidgetTimetables, val redraws: () -> Int)

    private fun TestScope.setup(): Setup {
        val backend = FakeBackend(backgroundScope)
        var redraws = 0
        val timetables = WidgetTimetables(backend.repository, backend.sync, NoFavorites, backgroundScope, redraw = { redraws++ }, now = { backend.now })
        return Setup(backend, timetables, { redraws })
    }

    private fun FakeBackend.serves(line: String, departure: String) {
        ffi.action(day) { args -> "[${scheduleJson(line, args.getValue("serviceDay").trim('"'), listOf(departure))}]" }
    }

    private suspend fun WidgetTimetables.firstDeparture(line: String) =
        load()?.line(line)?.terminals?.first()?.departures(ServiceDay.WEEKDAY)?.first()?.text

    @Test
    fun `a line page saving its line reaches the widgets`() = runTest {
        val (backend, timetables) = setup()
        backend.serves("25", "05:00")
        assertTrue(timetables.refresh())
        assertEquals("05:00", timetables.firstDeparture("25"))

        backend.ffi.action("actions:getRouteSchedule") { "[${scheduleJson("25", "lv", listOf("06:00"))}]" }
        backend.repository.fetchRouteSchedule("25")
        assertEquals("06:00", timetables.firstDeparture("25"))
    }

    @Test
    fun `only a rebuilt copy redraws the widgets`() = runTest {
        val setup = setup()
        setup.backend.serves("25", "05:00")
        assertTrue(setup.timetables.refresh())
        assertEquals(1, setup.redraws())

        assertTrue(setup.timetables.refresh())
        assertEquals(1, setup.redraws())

        setup.backend.ffi.action(day) { "[]" }
        assertFalse(setup.timetables.refresh(force = true))
        assertEquals(1, setup.redraws())
    }
}
