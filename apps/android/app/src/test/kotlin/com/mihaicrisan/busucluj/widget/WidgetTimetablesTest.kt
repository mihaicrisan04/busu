package com.mihaicrisan.busucluj.widget

import com.mihaicrisan.busucluj.data.FakeBackend
import com.mihaicrisan.busucluj.data.local.FavoriteRoute
import com.mihaicrisan.busucluj.data.local.FavoriteRouteDao
import com.mihaicrisan.busucluj.data.localSchedule
import com.mihaicrisan.busucluj.data.lostInFlight
import com.mihaicrisan.busucluj.data.model.ServiceDay
import com.mihaicrisan.busucluj.data.scheduleJson
import dev.convex.android.ClientException
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.double
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetTimetablesTest {
    private val changed = "actions:getChangedSchedules"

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

    /** Answers like the backend: rows whose version the phone lacks, and keys it has that aren't served. */
    private fun FakeBackend.serves(vararg rows: Row) {
        ffi.action(changed) { args ->
            val have = Json.parseToJsonElement(args.getValue("have")).jsonArray.flatMap { group ->
                val syncedAt = group.jsonObject.getValue("syncedAt").jsonPrimitive.double
                group.jsonObject.getValue("keys").jsonArray.map { it.jsonPrimitive.content to syncedAt }
            }.toMap()
            val sent = rows.filter { have[it.key] != it.syncedAt.toDouble() }
            val removed = have.keys - rows.map { it.key }.toSet()
            """{"changed":[${sent.joinToString(",") { it.json }}],"removed":[${removed.joinToString(",") { "\"$it\"" }}]}"""
        }
    }

    private data class Row(val line: String, val day: String, val departure: String, val syncedAt: Long = 1) {
        val key = "$line:$day"
        val json get() = scheduleJson(line, day, listOf(departure), syncedAt)
    }

    private fun FakeBackend.lastHave() = ffi.callArgs.last { it.first == changed }.second.getValue("have")

    private fun FakeBackend.saved() = scheduleDao.rows.map { Triple(it.routeShortName, it.serviceDay, it.inDepartures.single()) }.toSet()

    private suspend fun WidgetTimetables.firstDeparture(line: String) =
        load()?.line(line)?.terminals?.first()?.departures(ServiceDay.WEEKDAY)?.first()?.text

    @Test
    fun `a line page saving its line reaches the widgets`() = runTest {
        val (backend, timetables) = setup()
        backend.serves(Row("25", "lv", "05:00"))
        assertTrue(timetables.refresh())
        assertEquals("05:00", timetables.firstDeparture("25"))

        backend.ffi.action("actions:getRouteSchedule") { "[${scheduleJson("25", "lv", listOf("06:00"))}]" }
        backend.repository.fetchRouteSchedule("25")
        assertEquals("06:00", timetables.firstDeparture("25"))
    }

    @Test
    fun `only a rebuilt copy redraws the widgets`() = runTest {
        val setup = setup()
        setup.backend.serves(Row("25", "lv", "05:00"))
        assertTrue(setup.timetables.refresh())
        assertEquals(1, setup.redraws())

        assertTrue(setup.timetables.refresh())
        assertEquals(1, setup.redraws())

        setup.backend.serves()
        assertFalse(setup.timetables.refresh(force = true))
        assertEquals(1, setup.redraws())
    }

    @Test
    fun `a later refresh asks only for what changed and drops what is gone`() = runTest {
        val (backend, timetables) = setup()
        backend.serves(Row("25", "lv", "05:00"), Row("25", "s", "06:00"), Row("9", "lv", "07:00"), Row("M26", "d", "08:00"))
        assertTrue(timetables.refresh())
        assertEquals("[]", backend.lastHave())

        backend.now += WidgetTimetables.MAX_AGE_MS
        backend.serves(Row("25", "lv", "05:10", syncedAt = 2), Row("25", "s", "06:00"), Row("9", "lv", "07:00"))
        assertTrue(timetables.refresh())
        assertTrue(backend.lastHave().contains("25:lv"))
        assertEquals(setOf(Triple("25", "lv", "05:10"), Triple("25", "s", "06:00"), Triple("9", "lv", "07:00")), backend.saved())
        assertEquals("05:10", timetables.firstDeparture("25"))
        assertEquals("the line page reads the same row offline", "05:10", backend.repository.cachedRouteSchedule("25").first { it.serviceDay == "lv" }.inDepartures.single())

        // nothing changed: the copy stays, and counts as current again
        backend.now += WidgetTimetables.MAX_AGE_MS
        assertTrue(timetables.refresh())
        assertEquals(3, backend.saved().size)
        assertEquals(backend.now, timetables.savedAt.value?.toEpochMilli())
    }

    @Test
    fun `a line page's newer row doesn't hide another line's change`() = runTest {
        val (backend, timetables) = setup()
        backend.serves(Row("25", "lv", "05:00"), Row("9", "lv", "07:00"))
        timetables.refresh()

        val now = arrayOf(Row("25", "lv", "05:10", syncedAt = 2), Row("9", "lv", "07:10", syncedAt = 2))
        backend.serves(*now)
        backend.ffi.action("actions:getRouteSchedule") { "[${now[0].json}]" }
        backend.repository.fetchRouteSchedule("25")
        backend.now += WidgetTimetables.MAX_AGE_MS
        assertTrue(timetables.refresh())
        assertEquals(setOf(Triple("25", "lv", "05:10"), Triple("9", "lv", "07:10")), backend.saved())
    }

    @Test
    fun `a copy from an older version, a forced refresh and a week-old copy download everything`() = runTest {
        val (backend, timetables) = setup()
        val dropped = Row("99", "lv", "04:00")
        backend.serves(Row("25", "lv", "05:00"))
        // what 1.4.0 left: rows without versions and no record of a full download
        backend.scheduleDao.rows = listOf(localSchedule("25", "lv", 0), localSchedule(dropped.line, dropped.day, 0))
        backend.prefs.edit().putLong("allSchedulesCachedAt", backend.now - WidgetTimetables.MAX_AGE_MS).apply()
        assertTrue(timetables.refresh())
        assertEquals("[]", backend.lastHave())
        assertEquals(setOf(Triple("25", "lv", "05:00")), backend.saved())

        assertTrue(timetables.refresh(force = true))
        assertEquals("[]", backend.lastHave())

        repeat(13) {
            backend.now += WidgetTimetables.MAX_AGE_MS
            assertTrue(timetables.refresh())
            assertTrue(backend.lastHave() != "[]")
        }
        backend.now += WidgetTimetables.MAX_AGE_MS
        assertTrue(timetables.refresh())
        assertEquals("[]", backend.lastHave())
    }

    @Test
    fun `a clock set back after a refresh doesn't stop the next one`() = runTest {
        val (backend, timetables) = setup()
        backend.serves(Row("25", "lv", "05:00"))
        timetables.refresh()

        backend.now -= 30 * 24 * 60 * 60 * 1000L
        backend.serves(Row("25", "lv", "05:10", syncedAt = 2))
        assertTrue(timetables.refresh())
        assertEquals("05:10", timetables.firstDeparture("25"))
    }

    @Test
    fun `a backend without the new function is asked for whole days`() = runTest {
        val (backend, timetables) = setup()
        backend.serves(Row("25", "lv", "05:00"), Row("99", "lv", "04:00"))
        timetables.refresh()
        backend.now += WidgetTimetables.MAX_AGE_MS

        backend.ffi.action(changed) {
            throw ClientException.ServerException("[Request ID: 05d1a31f5a121d25] Server Error\nCould not find public function for '$changed'.\n")
        }
        backend.ffi.action("actions:getDaySchedules") { args ->
            val day = args.getValue("serviceDay").trim('"')
            "[${Row("25", day, "05:10", syncedAt = 2).json}]"
        }
        assertTrue(timetables.refresh())
        assertEquals(setOf("lv", "s", "d").map { Triple("25", it, "05:10") }.toSet(), backend.saved())

        // a day that fails leaves the copy as it was
        backend.now += WidgetTimetables.MAX_AGE_MS
        backend.ffi.action("actions:getDaySchedules") { args -> if ("lv" in args.getValue("serviceDay")) throw lostInFlight else "[]" }
        assertFalse(timetables.refresh())
        assertEquals(3, backend.saved().size)
    }

    @Test
    fun `a failed refresh or one that would drop everything keeps the copy and stays due`() = runTest {
        val (backend, timetables) = setup()
        backend.serves(Row("25", "lv", "05:00"))
        timetables.refresh()
        val savedAt = timetables.savedAt.value
        backend.now += WidgetTimetables.MAX_AGE_MS

        backend.ffi.action(changed) { throw lostInFlight }
        assertFalse(timetables.refresh())
        backend.serves()
        assertFalse(timetables.refresh())
        assertEquals("05:00", timetables.firstDeparture("25"))
        assertEquals(savedAt, timetables.savedAt.value)

        backend.serves(Row("25", "lv", "05:10", syncedAt = 2))
        assertTrue(timetables.refresh())
        assertEquals("05:10", timetables.firstDeparture("25"))
    }
}
