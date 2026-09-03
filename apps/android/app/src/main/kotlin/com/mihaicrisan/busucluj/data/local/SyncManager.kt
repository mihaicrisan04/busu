package com.mihaicrisan.busucluj.data.local

import android.util.Log
import com.mihaicrisan.busucluj.data.convex.ConvexService
import com.mihaicrisan.busucluj.data.convex.dto.PlainSchedule
import com.mihaicrisan.busucluj.data.convex.dto.PlainShapePoint
import com.mihaicrisan.busucluj.data.model.Coordinate
import kotlinx.coroutines.CancellationException

private const val TAG = "SyncManager"

/**
 * Cache-first access to the local Room mirror. Every fetch falls back to
 * whatever is cached when the network fails, so the app stays usable offline.
 */
class SyncManager(
    private val db: BusuDatabase,
    private val convex: ConvexService,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private var routesSyncedAt: Long? = null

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
            Log.e(TAG, "routes sync failed", e)
            return
        }
        val syncedAt = now()
        db.routeDao().upsert(remote.map { it.toLocal(syncedAt) })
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
        val newest = db.scheduleDao().newestCachedAt(routeShortName) ?: return false
        return CacheTtl.isFresh(newest, now(), CacheTtl.SCHEDULES_MS)
    }

    suspend fun cacheSchedule(routeShortName: String, rows: List<PlainSchedule>) {
        val cachedAt = now()
        db.scheduleDao().replace(routeShortName, rows.map { it.toLocal(cachedAt) })
    }

    suspend fun getCachedSchedule(routeShortName: String): List<PlainSchedule> =
        db.scheduleDao().forRoute(routeShortName).map { it.toDto() }
}
