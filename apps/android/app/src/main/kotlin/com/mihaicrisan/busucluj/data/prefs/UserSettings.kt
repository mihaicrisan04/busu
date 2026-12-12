package com.mihaicrisan.busucluj.data.prefs

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsStore by preferencesDataStore(name = "user_settings")

private val APPEARANCE = stringPreferencesKey("appearance")
private val MAP_TYPE = stringPreferencesKey("mapType")
private val SCHEDULES_VISITS = intPreferencesKey("schedulesVisits")
private val CAROUSEL_DISCOVERED = booleanPreferencesKey("schedulesCarouselDiscovered")

/** Theme choice. [SYSTEM] follows the device setting. */
enum class Appearance {
    SYSTEM,
    LIGHT,
    DARK,
    ;

    fun isDark(systemDark: Boolean) = when (this) {
        SYSTEM -> systemDark
        LIGHT -> false
        DARK -> true
    }
}

/** How the base map is drawn under the buses, picked from the map's map type button. */
enum class MapType {
    SIMPLE,
    TRAFFIC,
}

/**
 * Device-local preferences: whether onboarding has been seen, the theme, the
 * Vinerea Verde reminder switch, the Friday green, the bus marker style, the
 * map type, the line page's ticket shortcuts, and the station page's lines on the map and
 * lock screen.
 */
class UserSettings(private val context: Context) {
    val onboarded = BoolPref(context, "onboarded", default = false)

    val appearance: Flow<Appearance> = context.settingsStore.data.map { prefs ->
        prefs[APPEARANCE]?.let { runCatching { Appearance.valueOf(it) }.getOrNull() } ?: Appearance.SYSTEM
    }

    val mapType: Flow<MapType> = context.settingsStore.data.map { prefs ->
        prefs[MAP_TYPE]?.let { runCatching { MapType.valueOf(it) }.getOrNull() } ?: MapType.SIMPLE
    }

    val vinereaVerdeEnabled = BoolPref(context, "vinereaVerde", default = false)

    val detailedBusMarkers = BoolPref(context, "detailedBusMarkers", default = false)

    val showBuyTickets = BoolPref(context, "showBuyTickets", default = true)

    /** Off keeps the purples on Fridays too. */
    val greenOnFridays = BoolPref(context, "greenOnFridays", default = true)

    /** An open station draws its lines faintly on the map. */
    val stationLinesOnMap = BoolPref(context, "stationLinesOnMap", default = true)

    /** Opening a station puts its next buses on the lock screen. */
    val stationOnLockScreen = BoolPref(context, "stationOnLockScreen", default = true)

    suspend fun setAppearance(value: Appearance) {
        context.settingsStore.edit { it[APPEARANCE] = value.name }
    }

    suspend fun setMapType(value: MapType) {
        context.settingsStore.edit { it[MAP_TYPE] = value.name }
    }

    /**
     * Counts a Schedules visit and answers whether this one should hint that
     * rows swipe: the first visit and every third after, until a row has been
     * swiped — a reminder, not a nag.
     */
    suspend fun countSchedulesVisit(): Boolean {
        val prefs = context.settingsStore.edit { it[SCHEDULES_VISITS] = (it[SCHEDULES_VISITS] ?: 0) + 1 }
        return prefs[CAROUSEL_DISCOVERED] != true && (prefs[SCHEDULES_VISITS] ?: 0) % 3 == 1
    }

    suspend fun setCarouselDiscovered() {
        context.settingsStore.edit { it[CAROUSEL_DISCOVERED] = true }
    }
}

/** One switch in the settings store: its value as it changes, [default] until first set. */
class BoolPref internal constructor(private val context: Context, name: String, val default: Boolean) {
    private val key = booleanPreferencesKey(name)

    val flow: Flow<Boolean> = context.settingsStore.data.map { it[key] ?: default }

    suspend fun set(value: Boolean) {
        context.settingsStore.edit { it[key] = value }
    }

    @Composable
    fun collectAsState(): State<Boolean> = flow.collectAsStateWithLifecycle(default)
}

@Composable
fun rememberUserSettings(): UserSettings {
    val context = LocalContext.current.applicationContext
    return remember(context) { UserSettings(context) }
}
