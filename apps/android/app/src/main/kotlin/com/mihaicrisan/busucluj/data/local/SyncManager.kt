package com.mihaicrisan.busucluj.data.local

import android.content.SharedPreferences
import androidx.core.content.edit
import com.mihaicrisan.busucluj.data.convex.ConvexService
import com.mihaicrisan.busucluj.data.convex.dto.PlainSchedule
import com.mihaicrisan.busucluj.data.convex.dto.PlainShapePoint
import com.mihaicrisan.busucluj.data.model.Coordinate
import com.mihaicrisan.busucluj.telemetry.Telemetry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Cache-first access to the local Room mirror. Every fetch falls back to
 * whatever is cached when the network fails, so the app stays usable offline.
 */
class SyncManager(
    private val db: BusuDatabase,
    private val convex: ConvexService,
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
    private val purgeLock = Mutex()
    private var checkedScheduleCacheVersion = false

    /** Runs before any schedule-cache read; does work at most once per process. */
    private suspend fun purgeStaleScheduleCache() = purgeLock.withLock {
        if (checkedScheduleCacheVersion) return
        checkedScheduleCacheVersion = true
        if (prefs.getInt(scheduleCacheVersionKey, 0) >= scheduleCacheVersion) return
        db.scheduleDao().deleteAll()
        prefs.edit { putInt(scheduleCacheVersionKey, scheduleCacheVersion) }
    }

    // routes

    suspend fun syncRoutesIfNeeded() {
        val last = routesSyncedAt
        if (last != null && CacheTtl.isFresh(last, now(), CacheTtl.ROUTES_MS)) return
        syncRoutes()
    }

    suspend fun syncRoutes() {
        val remote = try {
            convex.getAllRoutes()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Telemetry.report(e, "sync.routes")
            return
        }
        if (remote.isEmpty()) return
        val syncedAt = now()
        db.routeDao().replaceAll(remote.map { it.toLocal(syncedAt) })
        routesSyncedAt = syncedAt
    }

    suspend fun getAllRoutes(): List<LocalRoute> = db.routeDao().all()

    // shapes

    suspend fun areShapesFresh(shapeIds: List<String>): Boolean {
        val cached = db.shapeDao().metadata(shapeIds).associate { it.shapeId to it.downloadedAt }
        return allShapesFresh(cached, shapeIds, now())
    }

    suspend fun cacheShape(shapeId: String, points: List<PlainShapePoint>): List<Coordinate> {
        val sorted = points.sortedBy { it.shapePtSequence }
        db.shapeDao().replace(shapeId, sorted.map { it.toLocal() }, now())
        return sorted.map { it.coordinate }
    }

    suspend fun getCachedShape(shapeId: String): List<Coordinate> =
        db.shapeDao().points(shapeId).map { it.coordinate }

    // schedules

    suspend fun isScheduleFresh(routeShortName: String): Boolean {
        purgeStaleScheduleCache()
        val newest = db.scheduleDao().newestCachedAt(routeShortName) ?: return false
        return CacheTtl.isFresh(newest, now(), CacheTtl.SCHEDULES_MS)
    }

    suspend fun cacheSchedule(routeShortName: String, rows: List<PlainSchedule>) {
        val cachedAt = now()
        db.scheduleDao().replace(routeShortName, rows.map { it.toLocal(cachedAt) })
    }

    suspend fun getCachedSchedule(routeShortName: String): List<PlainSchedule> {
        purgeStaleScheduleCache()
        return db.scheduleDao().forRoute(routeShortName).map { it.toDto() }
    }

    /** Every cached line's timetable for one service day. */
    suspend fun getCachedSchedules(serviceDay: String): List<PlainSchedule> {
        purgeStaleScheduleCache()
        return db.scheduleDao().forServiceDay(serviceDay).map { it.toDto() }
    }
}
