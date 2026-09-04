package com.mihaicrisan.busucluj.data.prefs

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsStore by preferencesDataStore(name = "user_settings")

private val ONBOARDED = booleanPreferencesKey("onboarded")
private val APPEARANCE = stringPreferencesKey("appearance")
private val VINEREA_VERDE = booleanPreferencesKey("vinereaVerde")
private val FLOATING_BUTTON_LABELS = booleanPreferencesKey("floatingButtonLabels")
private val DETAILED_BUS_MARKERS = booleanPreferencesKey("detailedBusMarkers")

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
 * Vinerea Verde reminder switch, the floating button labels and the bus marker style.
 */
class UserSettings(private val context: Context) {
    val onboarded: Flow<Boolean> = context.settingsStore.data.map { it[ONBOARDED] ?: false }

    val appearance: Flow<Appearance> = context.settingsStore.data.map { prefs ->
        prefs[APPEARANCE]?.let { runCatching { Appearance.valueOf(it) }.getOrNull() } ?: Appearance.SYSTEM
    }

    val vinereaVerdeEnabled: Flow<Boolean> = context.settingsStore.data.map { it[VINEREA_VERDE] ?: false }

    val floatingButtonLabels: Flow<Boolean> = context.settingsStore.data.map { it[FLOATING_BUTTON_LABELS] ?: true }

    val detailedBusMarkers: Flow<Boolean> = context.settingsStore.data.map { it[DETAILED_BUS_MARKERS] ?: false }

    suspend fun setOnboarded(value: Boolean) {
        context.settingsStore.edit { it[ONBOARDED] = value }
    }

    suspend fun setAppearance(value: Appearance) {
        context.settingsStore.edit { it[APPEARANCE] = value.name }
    }

    suspend fun setVinereaVerdeEnabled(value: Boolean) {
        context.settingsStore.edit { it[VINEREA_VERDE] = value }
    }

    suspend fun setFloatingButtonLabels(value: Boolean) {
        context.settingsStore.edit { it[FLOATING_BUTTON_LABELS] = value }
    }

    suspend fun setDetailedBusMarkers(value: Boolean) {
        context.settingsStore.edit { it[DETAILED_BUS_MARKERS] = value }
    }
}

@Composable
fun rememberUserSettings(): UserSettings {
    val context = LocalContext.current.applicationContext
    return remember(context) { UserSettings(context) }
}
