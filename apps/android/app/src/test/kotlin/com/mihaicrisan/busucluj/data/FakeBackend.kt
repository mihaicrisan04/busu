package com.mihaicrisan.busucluj.data

import android.content.SharedPreferences
import com.mihaicrisan.busucluj.data.convex.dto.StopDayLine
import com.mihaicrisan.busucluj.data.local.LineCache
import com.mihaicrisan.busucluj.data.local.LocalRoute
import com.mihaicrisan.busucluj.data.local.LocalSchedule
import com.mihaicrisan.busucluj.data.local.LocalShape
import com.mihaicrisan.busucluj.data.local.LocalStop
import com.mihaicrisan.busucluj.data.local.RouteDao
import com.mihaicrisan.busucluj.data.local.ScheduleDao
import com.mihaicrisan.busucluj.data.local.ShapeCacheMetadata
import com.mihaicrisan.busucluj.data.local.ShapeDao
import com.mihaicrisan.busucluj.data.local.StopDao
import com.mihaicrisan.busucluj.data.local.SyncManager
import com.mihaicrisan.busucluj.telemetry.ErrorReporter
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow

/** A repository over [FakeFfi] and in-memory Room tables, recording what its
 *  [ErrorReporter] would send: once per context and category. */
class FakeBackend(scope: CoroutineScope, var now: Long = 1_800_000_000_000L, val prefs: FakePrefs = FakePrefs()) {
    val ffi = FakeFfi()
    val routeDao = FakeRouteDao()
    val stopDao = FakeStopDao()
    val scheduleDao = FakeScheduleDao()
    val shapeDao = FakeShapeDao()
    val reports = mutableListOf<Pair<Throwable, String>>()
    val convex = convexOver(ffi)
    val sync = SyncManager(routeDao, stopDao, shapeDao, scheduleDao, prefs, now = { now })
    val linesDirectory: File = Files.createTempDirectory("lines").toFile().apply { deleteOnExit() }
    val lineCache = LineCache(linesDirectory, Dispatchers.Unconfined)
    val network = MutableStateFlow(true)
    private val reporter = ErrorReporter(isEnabled = { true }, canReachNetwork = { network.value }) { error, context, _ -> reports += error to context }
    val starredRouteIds = MutableStateFlow(emptySet<Int>())

    /** The day's timetable per stop; none by default, so a station shows its next passes alone. */
    var dayTimetable: suspend (stopId: Int) -> List<StopDayLine> = { emptyList() }
    val repository = TransitDataRepository(convex, sync, lineCache, scope, network, VehicleFeed(convex, prefs), reporter::report, starredRouteIds) { stopId, _ ->
        dayTimetable(stopId)
    }

    fun reported(context: String) = reports.filter { it.second == context }.map { it.first }
}

fun localRoute(id: Int, shortName: String = "$id") =
    LocalRoute(routeId = id, agencyId = 2, shortName = shortName, longName = "Line $shortName", routeType = 3, lastSyncedAt = 0)

fun localStop(id: Int, position: Int = 0, name: String = "Stop $id") =
    LocalStop(stopId = id, position = position, id = "s$id", name = name, latitude = 46.77, longitude = 23.59)

fun localSchedule(shortName: String, serviceDay: String, cachedAt: Long, departures: List<String> = listOf("05:45")) =
    LocalSchedule(shortName, serviceDay, "L", "S", "01.09.2026", "A", "B", departures, emptyList(), cachedAt)

class FakeRouteDao : RouteDao {
    var rows = listOf<LocalRoute>()
    var reads = 0

    override suspend fun all(): List<LocalRoute> {
        reads++
        return rows.sortedBy { it.shortName }
    }

    override suspend fun upsert(routes: List<LocalRoute>) {
        rows = (rows.associateBy { it.routeId } + routes.associateBy { it.routeId }).values.toList()
    }

    override suspend fun deleteAllExcept(routeIds: List<Int>) {
        rows = rows.filter { it.routeId in routeIds }
    }
}

class FakeStopDao : StopDao {
    var rows = listOf<LocalStop>()
    var writes = 0

    /** Stands in for a table that can't be read. */
    var readError: Exception? = null

    /** Stands in for a full disk. */
    var writeError: Exception? = null

    override suspend fun all(): List<LocalStop> {
        readError?.let { throw it }
        return rows.sortedBy { it.position }
    }

    override suspend fun deleteAll() {
        writeError?.let { throw it }
        rows = emptyList()
    }

    override suspend fun insert(stops: List<LocalStop>) {
        writes++
        rows += stops
    }
}

class FakeScheduleDao : ScheduleDao {
    var rows = listOf<LocalSchedule>()

    override suspend fun forRoute(routeShortName: String) = rows.filter { it.routeShortName == routeShortName }

    override suspend fun forServiceDay(serviceDay: String) = rows.filter { it.serviceDay == serviceDay }

    override suspend fun all() = rows

    override suspend fun deleteForRoute(routeShortName: String) {
        rows = rows.filter { it.routeShortName != routeShortName }
    }

    override suspend fun deleteAll() {
        rows = emptyList()
    }

    override suspend fun delete(routeShortName: String, serviceDay: String) {
        rows = rows.filter { it.routeShortName != routeShortName || it.serviceDay != serviceDay }
    }

    override suspend fun insert(rows: List<LocalSchedule>) {
        rows.forEach { delete(it.routeShortName, it.serviceDay) }
        this.rows += rows
    }
}

class FakeShapeDao : ShapeDao {
    var points = listOf<LocalShape>()
    val metadata = mutableMapOf<String, ShapeCacheMetadata>()

    override suspend fun points(shapeId: String) = points.filter { it.shapeId == shapeId }.sortedBy { it.sequence }

    override suspend fun metadata(shapeIds: List<String>) = shapeIds.mapNotNull(metadata::get)

    override suspend fun deletePoints(shapeId: String) {
        points = points.filter { it.shapeId != shapeId }
    }

    override suspend fun insertPoints(points: List<LocalShape>) {
        this.points += points
    }

    override suspend fun upsertMetadata(metadata: ShapeCacheMetadata) {
        this.metadata[metadata.shapeId] = metadata
    }
}

/** Only what the schedule cache and the vehicle feed touch; already on the current version, so
 *  seeded schedule rows aren't purged. */
class FakePrefs : SharedPreferences {
    private val ints = mutableMapOf("scheduleCacheVersion" to Int.MAX_VALUE)
    private val longs = mutableMapOf<String, Long>()
    private val booleans = mutableMapOf<String, Boolean>()

    override fun getInt(key: String, defValue: Int) = ints[key] ?: defValue

    override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
        override fun putInt(key: String, value: Int) = apply { ints[key] = value }
        override fun apply() = Unit
        override fun commit() = true
        override fun putString(key: String, value: String?) = this
        override fun putStringSet(key: String, values: MutableSet<String>?) = this
        override fun putLong(key: String, value: Long) = apply { longs[key] = value }
        override fun putFloat(key: String, value: Float) = this
        override fun putBoolean(key: String, value: Boolean) = apply { booleans[key] = value }
        override fun remove(key: String) = apply { longs.remove(key) }
        override fun clear() = this
    }

    override fun getAll(): MutableMap<String, *> = ints
    override fun getString(key: String, defValue: String?) = defValue
    override fun getStringSet(key: String, defValues: MutableSet<String>?) = defValues
    override fun getLong(key: String, defValue: Long) = longs[key] ?: defValue
    override fun getFloat(key: String, defValue: Float) = defValue
    override fun getBoolean(key: String, defValue: Boolean) = booleans[key] ?: defValue
    override fun contains(key: String) = key in ints || key in longs
    override fun registerOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit
    override fun unregisterOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit
}
