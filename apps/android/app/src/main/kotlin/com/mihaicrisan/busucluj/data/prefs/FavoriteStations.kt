package com.mihaicrisan.busucluj.data.prefs

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.mihaicrisan.busucluj.feature.tips.TipStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

private val Context.favoriteStationsStore by preferencesDataStore(name = "favorite_stations")

private val STATIONS = stringPreferencesKey("stations")

/** A starred station, with the name it had when starred so its row draws before the stop list loads. */
@Immutable
@Serializable
data class FavoriteStation(val stopId: Int, val name: String)

/** Starred stations, newest first. They never leave the phone. Twin of iOS `FavoriteStationsStore`. */
class FavoriteStationsStore(private val context: Context) {
    val stations: Flow<List<FavoriteStation>> = context.favoriteStationsStore.data.map { it[STATIONS].decoded() }

    suspend fun toggle(stopId: Int, name: String) {
        var added = false
        context.favoriteStationsStore.edit { prefs ->
            val saved = prefs[STATIONS].decoded()
            val updated = if (saved.any { it.stopId == stopId }) {
                saved.filterNot { it.stopId == stopId }
            } else {
                added = true
                listOf(FavoriteStation(stopId, name)) + saved
            }
            prefs[STATIONS] = Json.encodeToString(updated)
        }
        if (added) TipStore.favoriteAdded(station = true)
    }
}

private fun String?.decoded(): List<FavoriteStation> =
    this?.let { runCatching { Json.decodeFromString<List<FavoriteStation>>(it) }.getOrNull() }.orEmpty()
