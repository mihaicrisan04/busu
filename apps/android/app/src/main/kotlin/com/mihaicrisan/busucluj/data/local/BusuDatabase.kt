package com.mihaicrisan.busucluj.data.local

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import kotlinx.serialization.json.Json

class StringListConverter {
    @TypeConverter
    fun fromJson(value: String): List<String> = Json.decodeFromString(value)

    @TypeConverter
    fun toJson(value: List<String>): String = Json.encodeToString(value)
}

@Database(
    entities = [
        LocalRoute::class,
        LocalStop::class,
        LocalShape::class,
        ShapeCacheMetadata::class,
        LocalSchedule::class,
        FavoriteRoute::class,
    ],
    version = 3,
    exportSchema = true,
    autoMigrations = [
        AutoMigration(from = 1, to = 2), // adds the empty stops table
        AutoMigration(from = 2, to = 3), // adds schedules.syncedAt, null on saved rows
    ],
)
@TypeConverters(StringListConverter::class)
abstract class BusuDatabase : RoomDatabase() {
    abstract fun routeDao(): RouteDao
    abstract fun stopDao(): StopDao
    abstract fun shapeDao(): ShapeDao
    abstract fun scheduleDao(): ScheduleDao
    abstract fun favoriteRouteDao(): FavoriteRouteDao

    companion object {
        fun create(context: Context): BusuDatabase =
            Room.databaseBuilder(context, BusuDatabase::class.java, "busu.db").build()
    }
}
