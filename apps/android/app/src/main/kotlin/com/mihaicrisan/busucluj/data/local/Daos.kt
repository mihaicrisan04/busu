package com.mihaicrisan.busucluj.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.mihaicrisan.busucluj.feature.tips.TipStore
import com.mihaicrisan.busucluj.telemetry.AnalyticsEvent
import com.mihaicrisan.busucluj.telemetry.Telemetry
import kotlinx.coroutines.flow.Flow

@Dao
interface RouteDao {
    @Query("SELECT * FROM routes ORDER BY shortName")
    suspend fun all(): List<LocalRoute>

    @Upsert
    suspend fun upsert(routes: List<LocalRoute>)

    @Query("DELETE FROM routes WHERE routeId NOT IN (:routeIds)")
    suspend fun deleteAllExcept(routeIds: List<Int>)

    /** Mirror the feed: lines it no longer lists are dropped. */
    @Transaction
    suspend fun replaceAll(routes: List<LocalRoute>) {
        deleteAllExcept(routes.map { it.routeId })
        upsert(routes)
    }
}

@Dao
interface StopDao {
    @Query("SELECT * FROM stops ORDER BY position")
    suspend fun all(): List<LocalStop>

    @Query("DELETE FROM stops")
    suspend fun deleteAll()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(stops: List<LocalStop>)

    /** Mirror the feed: stops it no longer lists are dropped. */
    @Transaction
    suspend fun replaceAll(stops: List<LocalStop>) {
        deleteAll()
        insert(stops)
    }
}

@Dao
interface ShapeDao {
    @Query("SELECT * FROM shapes WHERE shapeId = :shapeId ORDER BY sequence")
    suspend fun points(shapeId: String): List<LocalShape>

    @Query("SELECT * FROM shape_cache_metadata WHERE shapeId IN (:shapeIds)")
    suspend fun metadata(shapeIds: List<String>): List<ShapeCacheMetadata>

    @Query("DELETE FROM shapes WHERE shapeId = :shapeId")
    suspend fun deletePoints(shapeId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPoints(points: List<LocalShape>)

    @Upsert
    suspend fun upsertMetadata(metadata: ShapeCacheMetadata)

    @Transaction
    suspend fun replace(shapeId: String, points: List<LocalShape>, downloadedAt: Long) {
        deletePoints(shapeId)
        insertPoints(points)
        upsertMetadata(ShapeCacheMetadata(shapeId, downloadedAt, points.size))
    }
}

@Dao
interface ScheduleDao {
    @Query("SELECT * FROM schedules WHERE routeShortName = :routeShortName")
    suspend fun forRoute(routeShortName: String): List<LocalSchedule>

    @Query("SELECT * FROM schedules WHERE serviceDay = :serviceDay")
    suspend fun forServiceDay(serviceDay: String): List<LocalSchedule>

    @Query("SELECT * FROM schedules")
    suspend fun all(): List<LocalSchedule>

    @Query("DELETE FROM schedules WHERE routeShortName = :routeShortName")
    suspend fun deleteForRoute(routeShortName: String)

    @Query("DELETE FROM schedules")
    suspend fun deleteAll()

    @Query("DELETE FROM schedules WHERE routeShortName = :routeShortName AND serviceDay = :serviceDay")
    suspend fun delete(routeShortName: String, serviceDay: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(rows: List<LocalSchedule>)

    @Transaction
    suspend fun replace(routeShortName: String, rows: List<LocalSchedule>) {
        deleteForRoute(routeShortName)
        insert(rows)
    }

    /** Mirror every line's timetable: lines the backend no longer lists are dropped. */
    @Transaction
    suspend fun replaceAll(rows: List<LocalSchedule>) {
        deleteAll()
        insert(rows)
    }

    /** Touches only the [changed] rows and the [removed] "line:serviceDay" keys, so a line page's save meanwhile stays. */
    @Transaction
    suspend fun apply(changed: List<LocalSchedule>, removed: List<String>) {
        removed.forEach { delete(it.substringBeforeLast(':'), it.substringAfterLast(':')) }
        insert(changed)
    }
}

@Dao
interface FavoriteRouteDao {
    @Query("SELECT * FROM favorite_routes ORDER BY addedAt DESC")
    fun observeAll(): Flow<List<FavoriteRoute>>

    @Query("SELECT * FROM favorite_routes ORDER BY addedAt DESC")
    suspend fun all(): List<FavoriteRoute>

    @Upsert
    suspend fun add(route: FavoriteRoute)

    @Query("DELETE FROM favorite_routes WHERE routeId = :routeId")
    suspend fun remove(routeId: Int)

    /** Star or unstar [route]: the one write path for favourites. */
    suspend fun toggle(route: FavoriteRoute, isFavorite: Boolean) {
        if (isFavorite) {
            remove(route.routeId)
            Telemetry.track(AnalyticsEvent.FavoriteRemoved(route.shortName))
        } else {
            add(route)
            Telemetry.track(AnalyticsEvent.FavoriteAdded(route.shortName))
            TipStore.favoriteAdded(station = false)
        }
    }
}
