package com.mihaicrisan.busucluj.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface RouteDao {
    @Query("SELECT * FROM routes ORDER BY shortName")
    suspend fun all(): List<LocalRoute>

    @Upsert
    suspend fun upsert(routes: List<LocalRoute>)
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

    @Query("SELECT MAX(cachedAt) FROM schedules WHERE routeShortName = :routeShortName")
    suspend fun newestCachedAt(routeShortName: String): Long?

    @Query("DELETE FROM schedules WHERE routeShortName = :routeShortName")
    suspend fun deleteForRoute(routeShortName: String)

    @Query("DELETE FROM schedules")
    suspend fun deleteAll()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(rows: List<LocalSchedule>)

    @Transaction
    suspend fun replace(routeShortName: String, rows: List<LocalSchedule>) {
        deleteForRoute(routeShortName)
        insert(rows)
    }
}

@Dao
interface FavoriteRouteDao {
    @Query("SELECT * FROM favorite_routes ORDER BY addedAt")
    fun observeAll(): Flow<List<FavoriteRoute>>

    @Query("SELECT * FROM favorite_routes ORDER BY addedAt")
    suspend fun all(): List<FavoriteRoute>

    @Upsert
    suspend fun add(route: FavoriteRoute)

    @Query("DELETE FROM favorite_routes WHERE routeId = :routeId")
    suspend fun remove(routeId: Int)
}
