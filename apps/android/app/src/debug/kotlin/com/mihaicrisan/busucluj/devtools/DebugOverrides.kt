package com.mihaicrisan.busucluj.devtools

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.mihaicrisan.busucluj.data.LiveStatus
import com.mihaicrisan.busucluj.data.StateOverride
import com.mihaicrisan.busucluj.design.BrandTone
import com.mihaicrisan.busucluj.design.DarkGreenTrial
import com.mihaicrisan.busucluj.map.cluster.VehicleClusterEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

private val Context.debugStore by preferencesDataStore(name = "debug_overrides")

private val LIVE_STATUS = stringPreferencesKey("forceLiveStatus")
private val HOLD_LOADING = booleanPreferencesKey("holdLoading")
private val FORCE_EMPTY = booleanPreferencesKey("forceEmpty")
private val STATUS_URL = stringPreferencesKey("statusUrl")
private val SOLO_CUTOFF = doublePreferencesKey("soloCutoff")
private val SHOWS_MAP_SCALE = booleanPreferencesKey("showsMapScale")
private val BRAND_TONE = stringPreferencesKey("brandTone")
private val DARK_GREEN_TRIAL = stringPreferencesKey("darkGreenTrial")

/** Map clustering knobs tuned from Settings → Developer. */
data class MapTuning(
    /** Metres per dp below which every bus is its own marker. */
    val soloCutoff: Double = VehicleClusterEngine.SOLO_BELOW_METERS_PER_UNIT,
    /** The map shows its zoom readout. */
    val showsMapScale: Boolean = false,
)

/** The persisted switches behind every [StateOverride] seam. */
object DebugOverrides {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _state = MutableStateFlow(StateOverride())
    val state: StateFlow<StateOverride> = _state.asStateFlow()
    private val _mapTuning = MutableStateFlow(MapTuning())
    val mapTuning: StateFlow<MapTuning> = _mapTuning.asStateFlow()
    private var appContext: Context? = null

    fun install(context: Context) {
        appContext = context.applicationContext
        WhatsNewDebug.install(context)
        scope.launch {
            // the forced app gate isn't stored, so it survives store updates but not a relaunch
            context.applicationContext.debugStore.data.collect {
                _state.value = it.toOverride().copy(appGate = _state.value.appGate)
                _mapTuning.value = it.toMapTuning()
            }
        }
    }

    fun update(transform: (StateOverride) -> StateOverride) {
        val next = transform(_state.value)
        _state.value = next
        val context = appContext ?: return
        scope.launch {
            context.debugStore.edit { prefs ->
                next.liveStatus?.let { prefs[LIVE_STATUS] = it.name } ?: prefs.remove(LIVE_STATUS)
                prefs[HOLD_LOADING] = next.holdLoading
                prefs[FORCE_EMPTY] = next.forceEmpty
                prefs[STATUS_URL] = next.statusUrl
                next.brandTone?.let { prefs[BRAND_TONE] = it.name } ?: prefs.remove(BRAND_TONE)
                prefs[DARK_GREEN_TRIAL] = next.darkGreenTrial.name
            }
        }
    }

    fun reset() = update { StateOverride() }

    fun updateMapTuning(transform: (MapTuning) -> MapTuning) {
        val next = transform(_mapTuning.value)
        _mapTuning.value = next
        val context = appContext ?: return
        scope.launch {
            context.debugStore.edit { prefs ->
                prefs[SOLO_CUTOFF] = next.soloCutoff
                prefs[SHOWS_MAP_SCALE] = next.showsMapScale
            }
        }
    }

    private fun Preferences.toOverride() = StateOverride(
        liveStatus = this[LIVE_STATUS]?.let { runCatching { LiveStatus.valueOf(it) }.getOrNull() },
        holdLoading = this[HOLD_LOADING] ?: false,
        forceEmpty = this[FORCE_EMPTY] ?: false,
        statusUrl = this[STATUS_URL] ?: "",
        brandTone = this[BRAND_TONE]?.let { runCatching { BrandTone.valueOf(it) }.getOrNull() },
        darkGreenTrial = this[DARK_GREEN_TRIAL]?.let { runCatching { DarkGreenTrial.valueOf(it) }.getOrNull() }
            ?: DarkGreenTrial.SHIPPED,
    )

    private fun Preferences.toMapTuning() = MapTuning(
        soloCutoff = this[SOLO_CUTOFF] ?: VehicleClusterEngine.SOLO_BELOW_METERS_PER_UNIT,
        showsMapScale = this[SHOWS_MAP_SCALE] ?: false,
    )
}
