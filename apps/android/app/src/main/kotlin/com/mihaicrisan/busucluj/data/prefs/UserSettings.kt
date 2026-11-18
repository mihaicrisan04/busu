package com.mihaicrisan.busucluj.data.prefs

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsStore by preferencesDataStore(name = "user_settings")

private val ONBOARDED = booleanPreferencesKey("onboarded")
private val APPEARANCE = stringPreferencesKey("appearance")
private val VINEREA_VERDE = booleanPreferencesKey("vinereaVerde")
private val DETAILED_BUS_MARKERS = booleanPreferencesKey("detailedBusMarkers")
private val SHOW_BUY_TICKETS = booleanPreferencesKey("showBuyTickets")
private val GREEN_ON_FRIDAYS = booleanPreferencesKey("greenOnFridays")
private val STATION_LINES_ON_MAP = booleanPreferencesKey("stationLinesOnMap")
private val STATION_ON_LOCK_SCREEN = booleanPreferencesKey("stationOnLockScreen")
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

/**
 * Device-local preferences: whether onboarding has been seen, the theme, the
 * Vinerea Verde reminder switch, the Friday green, the bus marker style, the
 * line page's ticket shortcuts, and the station page's lines on the map and
 * lock screen.
 */
class UserSettings(private val context: Context) {
    val onboarded: Flow<Boolean> = context.settingsStore.data.map { it[ONBOARDED] ?: false }

    val appearance: Flow<Appearance> = context.settingsStore.data.map { prefs ->
        prefs[APPEARANCE]?.let { runCatching { Appearance.valueOf(it) }.getOrNull() } ?: Appearance.SYSTEM
    }

    val vinereaVerdeEnabled: Flow<Boolean> = context.settingsStore.data.map { it[VINEREA_VERDE] ?: false }

    val detailedBusMarkers: Flow<Boolean> = context.settingsStore.data.map { it[DETAILED_BUS_MARKERS] ?: false }

    val showBuyTickets: Flow<Boolean> = context.settingsStore.data.map { it[SHOW_BUY_TICKETS] ?: true }

    /** Off keeps the purples on Fridays too. */
    val greenOnFridays: Flow<Boolean> = context.settingsStore.data.map { it[GREEN_ON_FRIDAYS] ?: true }

    /** An open station draws its lines faintly on the map. */
    val stationLinesOnMap: Flow<Boolean> = context.settingsStore.data.map { it[STATION_LINES_ON_MAP] ?: false }

    /** Opening a station puts its next buses on the lock screen. */
    val stationOnLockScreen: Flow<Boolean> = context.settingsStore.data.map { it[STATION_ON_LOCK_SCREEN] ?: true }

    suspend fun setOnboarded(value: Boolean) {
        context.settingsStore.edit { it[ONBOARDED] = value }
    }

    suspend fun setAppearance(value: Appearance) {
        context.settingsStore.edit { it[APPEARANCE] = value.name }
    }

    suspend fun setVinereaVerdeEnabled(value: Boolean) {
        context.settingsStore.edit { it[VINEREA_VERDE] = value }
    }

    suspend fun setDetailedBusMarkers(value: Boolean) {
        context.settingsStore.edit { it[DETAILED_BUS_MARKERS] = value }
    }

    suspend fun setShowBuyTickets(value: Boolean) {
        context.settingsStore.edit { it[SHOW_BUY_TICKETS] = value }
    }

    suspend fun setGreenOnFridays(value: Boolean) {
        context.settingsStore.edit { it[GREEN_ON_FRIDAYS] = value }
    }

    suspend fun setStationLinesOnMap(value: Boolean) {
        context.settingsStore.edit { it[STATION_LINES_ON_MAP] = value }
    }

    suspend fun setStationOnLockScreen(value: Boolean) {
        context.settingsStore.edit { it[STATION_ON_LOCK_SCREEN] = value }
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

@Composable
fun rememberUserSettings(): UserSettings {
    val context = LocalContext.current.applicationContext
    return remember(context) { UserSettings(context) }
}
