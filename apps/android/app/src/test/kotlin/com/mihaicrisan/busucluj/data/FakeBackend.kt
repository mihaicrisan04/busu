package com.mihaicrisan.busucluj.data

import android.content.SharedPreferences
import com.mihaicrisan.busucluj.data.local.LocalRoute
import com.mihaicrisan.busucluj.data.local.LocalSchedule
import com.mihaicrisan.busucluj.data.local.LocalShape
import com.mihaicrisan.busucluj.data.local.RouteDao
import com.mihaicrisan.busucluj.data.local.ScheduleDao
import com.mihaicrisan.busucluj.data.local.ShapeCacheMetadata
import com.mihaicrisan.busucluj.data.local.ShapeDao
import com.mihaicrisan.busucluj.data.local.SyncManager
import com.mihaicrisan.busucluj.telemetry.ErrorReporter
import kotlinx.coroutines.CoroutineScope

/** A repository over [FakeFfi] and in-memory Room tables, recording what its
 *  [ErrorReporter] would send: once per context and category. */
class FakeBackend(scope: CoroutineScope, var now: Long = 1_800_000_000_000L) {
    val ffi = FakeFfi()
    val routeDao = FakeRouteDao()
    val scheduleDao = FakeScheduleDao()
    val reports = mutableListOf<Pair<Throwable, String>>()
    val convex = convexOver(ffi)
    val sync = SyncManager(routeDao, FakeShapeDao(), scheduleDao, FakePrefs(), now = { now })
    private val reporter = ErrorReporter(isEnabled = { true }) { error, context, _ -> reports += error to context }
    val repository = TransitDataRepository(convex, sync, scope, reporter::report)

    fun reported(context: String) = reports.filter { it.second == context }.map { it.first }
}

fun localRoute(id: Int, shortName: String = "$id") =
    LocalRoute(routeId = id, agencyId = 2, shortName = shortName, longName = "Line $shortName", routeType = 3, lastSyncedAt = 0)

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

class FakeScheduleDao : ScheduleDao {
    var rows = listOf<LocalSchedule>()

    override suspend fun forRoute(routeShortName: String) = rows.filter { it.routeShortName == routeShortName }

    override suspend fun forServiceDay(serviceDay: String) = rows.filter { it.serviceDay == serviceDay }

    override suspend fun newestCachedAt(routeShortName: String) = forRoute(routeShortName).maxOfOrNull { it.cachedAt }

    override suspend fun deleteForRoute(routeShortName: String) {
        rows = rows.filter { it.routeShortName != routeShortName }
    }

    override suspend fun deleteAll() {
        rows = emptyList()
    }

    override suspend fun insert(rows: List<LocalSchedule>) {
        this.rows += rows
    }
}

class FakeShapeDao : ShapeDao {
    override suspend fun points(shapeId: String) = emptyList<LocalShape>()

    override suspend fun metadata(shapeIds: List<String>) = emptyList<ShapeCacheMetadata>()

    override suspend fun deletePoints(shapeId: String) = Unit

    override suspend fun insertPoints(points: List<LocalShape>) = Unit

    override suspend fun upsertMetadata(metadata: ShapeCacheMetadata) = Unit
}

/** Only what the schedule-cache version check touches; already on the current
 *  version, so seeded schedule rows aren't purged. */
class FakePrefs : SharedPreferences {
    private val ints = mutableMapOf("scheduleCacheVersion" to Int.MAX_VALUE)

    override fun getInt(key: String, defValue: Int) = ints[key] ?: defValue

    override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
        override fun putInt(key: String, value: Int) = apply { ints[key] = value }
        override fun apply() = Unit
        override fun commit() = true
        override fun putString(key: String, value: String?) = this
        override fun putStringSet(key: String, values: MutableSet<String>?) = this
        override fun putLong(key: String, value: Long) = this
        override fun putFloat(key: String, value: Float) = this
        override fun putBoolean(key: String, value: Boolean) = this
        override fun remove(key: String) = this
        override fun clear() = this
    }

    override fun getAll(): MutableMap<String, *> = ints
    override fun getString(key: String, defValue: String?) = defValue
    override fun getStringSet(key: String, defValues: MutableSet<String>?) = defValues
    override fun getLong(key: String, defValue: Long) = defValue
    override fun getFloat(key: String, defValue: Float) = defValue
    override fun getBoolean(key: String, defValue: Boolean) = defValue
    override fun contains(key: String) = key in ints
    override fun registerOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit
    override fun unregisterOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit
}
