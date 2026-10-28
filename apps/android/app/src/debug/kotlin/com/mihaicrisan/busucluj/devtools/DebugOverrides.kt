package com.mihaicrisan.busucluj.devtools

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.mihaicrisan.busucluj.data.LiveStatus
import com.mihaicrisan.busucluj.data.StateOverride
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

/** The persisted switches behind every [StateOverride] seam. */
object DebugOverrides {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _state = MutableStateFlow(StateOverride())
    val state: StateFlow<StateOverride> = _state.asStateFlow()
    private var appContext: Context? = null

    fun install(context: Context) {
        appContext = context.applicationContext
        scope.launch {
            // the forced app gate isn't stored, so it survives store updates but not a relaunch
            context.applicationContext.debugStore.data.collect { _state.value = it.toOverride().copy(appGate = _state.value.appGate) }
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
            }
        }
    }

    fun reset() = update { StateOverride() }

    private fun Preferences.toOverride() = StateOverride(
        liveStatus = this[LIVE_STATUS]?.let { runCatching { LiveStatus.valueOf(it) }.getOrNull() },
        holdLoading = this[HOLD_LOADING] ?: false,
        forceEmpty = this[FORCE_EMPTY] ?: false,
        statusUrl = this[STATUS_URL] ?: "",
    )
}
