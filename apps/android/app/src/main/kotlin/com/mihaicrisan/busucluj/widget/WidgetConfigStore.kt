package com.mihaicrisan.busucluj.widget

import android.content.Context
import androidx.core.content.edit
import com.mihaicrisan.busucluj.data.prefs.FavoriteStation
import com.mihaicrisan.busucluj.station.StationTimes
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * What a station widget last fetched: the live buses and when that fetch
 * succeeded, when it last tried, and the station's timetable underneath.
 */
@Serializable
data class StationSnapshot(
    val live: List<StationTimes.Live> = emptyList(),
    val fetchedAtMillis: Long? = null,
    val checkedAtMillis: Long = 0,
    val timetable: StationTimes.Timetable? = null,
)

/**
 * What each placed widget shows, by app widget id: the picked lines of a board
 * (null slots follow the favorites), or a station and its last arrivals. Plain
 * preferences, so the alarm that keeps widgets current reads them without Glance.
 */
class WidgetConfigStore(context: Context) {
    private val prefs = context.getSharedPreferences("widgets", Context.MODE_PRIVATE)

    fun slots(appWidgetId: Int, kind: BoardKind): List<String?> {
        val saved = prefs.getString("$appWidgetId.slots", null)
            ?.let { runCatching { Json.decodeFromString<List<String?>>(it) }.getOrNull() }
            .orEmpty()
        return List(kind.slots) { saved.getOrNull(it) }
    }

    fun setSlots(appWidgetId: Int, slots: List<String?>) {
        prefs.edit { putString("$appWidgetId.slots", Json.encodeToString(slots)) }
    }

    fun station(appWidgetId: Int): FavoriteStation? = decode("$appWidgetId.station")

    fun setStation(appWidgetId: Int, station: FavoriteStation) {
        prefs.edit {
            putString("$appWidgetId.station", Json.encodeToString(station))
            remove("$appWidgetId.snapshot")
        }
    }

    fun snapshot(appWidgetId: Int): StationSnapshot? = decode("$appWidgetId.snapshot")

    fun setSnapshot(appWidgetId: Int, snapshot: StationSnapshot) {
        prefs.edit { putString("$appWidgetId.snapshot", Json.encodeToString(snapshot)) }
    }

    fun remove(appWidgetIds: IntArray) {
        prefs.edit {
            appWidgetIds.forEach { id -> listOf("slots", "station", "snapshot").forEach { remove("$id.$it") } }
        }
    }

    private inline fun <reified T> decode(key: String): T? =
        prefs.getString(key, null)?.let { runCatching { Json.decodeFromString<T>(it) }.getOrNull() }
}
