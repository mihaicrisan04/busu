package com.mihaicrisan.busucluj.feature.tips

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.mihaicrisan.busucluj.BuildConfig
import java.time.Instant
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.serialization.json.Json

/** [TipRules] with their state saved in SharedPreferences "busu.tips", and the tip up this launch. */
object TipStore {
    private const val PREFS = "busu.tips"
    private const val KEY = "state"
    private val json = Json { ignoreUnknownKeys = true }

    private var prefs: SharedPreferences? = null

    private val _state = MutableStateFlow(TipState())
    val state: StateFlow<TipState> = _state.asStateFlow()

    private val _session = MutableStateFlow(TipSession())
    val session: StateFlow<TipSession> = _session.asStateFlow()

    fun install(context: Context) {
        prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).also { prefs ->
            prefs.getString(KEY, null)
                ?.let { runCatching { json.decodeFromString<TipState>(it) }.getOrNull() }
                ?.let { _state.value = it }
        }
    }

    fun setOnboarded(onboarded: Boolean) = _session.update { it.copy(onboarded = onboarded) }

    /** Opened from a widget, a notification or a link: no tip until Busu goes to the background. */
    fun startQuietSession() = _session.update { it.copy(quiet = true, showing = null) }

    fun endQuietSession() = _session.update { it.copy(quiet = false) }

    fun lineOpened() {
        _session.update { TipRules.lineVisitStarted(_state.value, it) }
        save(TipRules::lineOpened)
    }

    /** The rider changed a line's direction, by any of its controls. */
    fun directionChanged() = save(TipRules::directionChanged)

    fun stationOpened() = save(TipRules::stationOpened)

    fun favoriteAdded(station: Boolean) = save { TipRules.favoriteAdded(it, station) }

    /** True while [tip] is up, or when it may go up now. */
    fun mayShow(tip: AppTip, now: Instant = Instant.now()): Boolean =
        _session.value.showing == tip || TipRules.mayShow(tip, _state.value, _session.value, now, BuildConfig.DEBUG)

    /** Puts [tip] up when it may show now; true while it is the one up. */
    fun claim(tip: AppTip, now: Instant = Instant.now()): Boolean {
        if (_session.value.showing == tip) return true
        if (!mayShow(tip, now)) return false
        _session.update { it.copy(showing = tip) }
        save { TipRules.shown(it, now) }
        return true
    }

    /** [tip] was tapped away, or its place went away: down now, and for good once read ([TipRules.closed]). */
    fun close(tip: AppTip, tapped: Boolean = false, now: Instant = Instant.now()) {
        if (_session.value.showing != tip) return
        _session.update { it.copy(showing = null) }
        save { TipRules.closed(it, tip, now, tapped) }
    }

    /** Favourites saved before tips existed: once at startup. */
    fun riderAlreadyHas(favoriteLines: Boolean, favoriteStations: Boolean) =
        save { TipRules.riderAlreadyHas(it, favoriteLines, favoriteStations) }

    /** Every tip can show again, right away. */
    fun reset() {
        _session.update { it.copy(showing = null, directionDoneOnOpen = false) }
        save { TipState() }
    }

    /** Called from the main thread and from the favourites' writers. */
    @Synchronized
    private fun save(transform: (TipState) -> TipState) {
        val next = _state.updateAndGet(transform)
        _session.update { session -> if (session.showing in next.retired) session.copy(showing = null) else session }
        prefs?.edit { putString(KEY, json.encodeToString(next)) }
    }
}
