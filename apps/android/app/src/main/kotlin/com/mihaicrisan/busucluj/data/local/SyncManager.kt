package com.mihaicrisan.busucluj.data.local

import android.content.SharedPreferences
import androidx.core.content.edit
import com.mihaicrisan.busucluj.data.convex.dto.PlainRoute
import com.mihaicrisan.busucluj.data.convex.dto.PlainSchedule
import com.mihaicrisan.busucluj.data.convex.dto.PlainShapePoint
import com.mihaicrisan.busucluj.data.convex.dto.PlainStop
import com.mihaicrisan.busucluj.data.convex.dto.ScheduleChanges
import com.mihaicrisan.busucluj.data.model.Coordinate
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * The local Room mirror the repository reads first and falls back to when the
 * network fails, so the app stays usable offline.
 */
class SyncManager(
    private val routeDao: RouteDao,
    private val stopDao: StopDao,
    private val shapeDao: ShapeDao,
    private val scheduleDao: ScheduleDao,
    private val prefs: SharedPreferences,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private var routesSyncedAt: Long? = null

    /**
     * Bump to drop every cached schedule row on next launch — for when bad data
     * was cached client-side (v2: pre-fix scraper merged adjacent CSV cells into
     * entries like "14:5800").
     */
    private val scheduleCacheVersion = 2
    private val scheduleCacheVersionKey = "scheduleCacheVersion"
    private val allSchedulesCachedAtKey = "allSchedulesCachedAt"
    private val allSchedulesDownloadedAtKey = "allSchedulesDownloadedAt"
    private val purgeLock = Mutex()
    private var checkedScheduleCacheVersion = false
    private val scheduleWrites = AtomicLong()

    /** Changes on every write to the schedules cache, so a copy built from it can tell it's stale. */
    val schedulesRevision: Long get() = scheduleWrites.get()

    /** Runs before any schedule-cache read; does work at most once per process. */
    private suspend fun purgeStaleScheduleCache() {
        purgeLock.withLock {
            if (checkedScheduleCacheVersion) return
            checkedScheduleCacheVersion = true
            if (prefs.getInt(scheduleCacheVersionKey, 0) >= scheduleCacheVersion) return
            scheduleDao.deleteAll()
            scheduleWrites.incrementAndGet()
            prefs.edit {
                putInt(scheduleCacheVersionKey, scheduleCacheVersion)
                remove(allSchedulesCachedAtKey)
                remove(allSchedulesDownloadedAtKey)
            }
        }
    }

    // routes

    fun areRoutesFresh(): Boolean = routesSyncedAt?.let { CacheTtl.isFresh(it, now(), CacheTtl.ROUTES_MS) } == true

    /** Mirrors the fetched feed. An empty feed leaves the cache alone. */
    suspend fun storeRoutes(remote: List<PlainRoute>) {
        val syncedAt = now()
        if (remote.isNotEmpty()) routeDao.replaceAll(remote.map { it.toLocal(syncedAt) })
        routesSyncedAt = syncedAt
    }

    suspend fun getAllRoutes(): List<LocalRoute> = routeDao.all()

    // stops

    suspend fun storeStops(stops: List<PlainStop>) = stopDao.replaceAll(stops.mapIndexed { index, stop -> stop.toLocal(index) })

    suspend fun getAllStops(): List<PlainStop> = stopDao.all().map { it.toDto() }

    // shapes

    suspend fun areShapesFresh(shapeIds: List<String>): Boolean {
        val cached = shapeDao.metadata(shapeIds).associate { it.shapeId to it.downloadedAt }
        return allShapesFresh(cached, shapeIds, now())
    }

    suspend fun cacheShape(shapeId: String, points: List<PlainShapePoint>): List<Coordinate> {
        val sorted = points.sortedBy { it.shapePtSequence }
        shapeDao.replace(shapeId, sorted.map { it.toLocal() }, now())
        return sorted.map { it.coordinate }
    }

    suspend fun getCachedShape(shapeId: String): List<Coordinate> =
        shapeDao.points(shapeId).map { it.coordinate }

    // schedules

    suspend fun cacheSchedule(routeShortName: String, rows: List<PlainSchedule>) {
        purgeStaleScheduleCache()
        val cachedAt = now()
        scheduleDao.replace(routeShortName, rows.map { it.toLocal(cachedAt) })
        scheduleWrites.incrementAndGet()
    }

    suspend fun getCachedSchedule(routeShortName: String): List<PlainSchedule> {
        purgeStaleScheduleCache()
        return scheduleDao.forRoute(routeShortName).map { it.toDto() }
    }

    /**
     * Every line's three service days in one go, the copy the widgets read offline.
     * Line pages keep refreshing their own line in the same table.
     */
    suspend fun cacheAllSchedules(rows: List<PlainSchedule>) {
        purgeStaleScheduleCache()
        val cachedAt = now()
        scheduleDao.replaceAll(rows.map { it.toLocal(cachedAt) })
        scheduleWrites.incrementAndGet()
        prefs.edit {
            putLong(allSchedulesCachedAtKey, cachedAt)
            putLong(allSchedulesDownloadedAtKey, cachedAt)
        }
    }

    /** Brings the copy [cacheAllSchedules] saved up to date with what changed since. */
    suspend fun applyScheduleChanges(changes: ScheduleChanges) {
        purgeStaleScheduleCache()
        val cachedAt = now()
        scheduleDao.apply(changes.changed.map { it.toLocal(cachedAt) }, changes.removed)
        scheduleWrites.incrementAndGet()
        prefs.edit { putLong(allSchedulesCachedAtKey, cachedAt) }
    }

    /** When every row was last downloaded together, in epoch milliseconds; null for a copy an older version saved. */
    fun allSchedulesDownloadedAt(): Long? = prefs.getLong(allSchedulesDownloadedAtKey, 0).takeIf { it > 0 }

    /** When the whole copy was last known current, in epoch milliseconds. */
    fun allSchedulesCachedAt(): Long? = prefs.getLong(allSchedulesCachedAtKey, 0).takeIf { it > 0 }

    suspend fun getAllCachedSchedules(): List<PlainSchedule> {
        purgeStaleScheduleCache()
        return scheduleDao.all().map { it.toDto() }
    }

    /** Every cached line's timetable for one service day. */
    suspend fun getCachedSchedules(serviceDay: String): List<PlainSchedule> {
        purgeStaleScheduleCache()
        return scheduleDao.forServiceDay(serviceDay).map { it.toDto() }
    }
}
