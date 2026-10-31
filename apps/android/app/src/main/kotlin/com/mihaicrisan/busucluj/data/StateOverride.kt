package com.mihaicrisan.busucluj.data

import androidx.compose.runtime.Immutable
import com.mihaicrisan.busucluj.design.BrandTone
import com.mihaicrisan.busucluj.design.DarkGreenTrial
import java.time.Duration
import java.time.Instant
import java.time.temporal.ChronoUnit

/**
 * A loading, empty, night, offline or app gate state, or the Vinerea Verde green,
 * pinned in place so it can be reviewed on a device. Only debug builds can set one (Settings → Developer);
 * release always reads the empty override and runs on real data.
 */
@Immutable
data class StateOverride(
    /** Shown instead of the real live status. Null follows the real one. */
    val liveStatus: LiveStatus? = null,
    /** Skeletons and the loading pill stay up after data arrives. */
    val holdLoading: Boolean = false,
    /** Stations have no arrivals, favourites are hidden, lines have no timetable. */
    val forceEmpty: Boolean = false,
    /** The app gate shown whatever `status.json` says. Never persisted: the gate covers Settings, so a relaunch is the way back. */
    val appGate: AppGateOverride? = null,
    /** Where the app gate reads `status.json` from. Blank reads busu-cluj.app. */
    val statusUrl: String = "",
    /** The brand tone worn whatever the day. Null follows the day. */
    val brandTone: BrandTone? = null,
    /** Which dark-theme greens the app wears (BUSU-74 trial). */
    val darkGreenTrial: DarkGreenTrial = DarkGreenTrial.SHIPPED,
) {
    val forcedStatus: LiveStatus? get() = liveStatus ?: LiveStatus.LOADING.takeIf { holdLoading }

    /** The live status shown: the forced one, else what the real data says. */
    fun status(isOffline: Boolean, hasVehicles: Boolean, firstTickAtMs: Long?, nowMs: Long): LiveStatus =
        forcedStatus ?: LiveStatus.resolve(isOffline, hasVehicles, firstTickAtMs, nowMs)

    /** Station arrivals stay skeletons. */
    val holdsArrivals: Boolean get() = forcedStatus == LiveStatus.LOADING

    /** Station arrivals read as none. */
    val hidesArrivals: Boolean get() = forceEmpty || forcedStatus == LiveStatus.ASLEEP || forcedStatus == LiveStatus.OFFLINE

    /** No live bus on the map. */
    val hidesVehicles: Boolean get() = forcedStatus.let { it != null && it != LiveStatus.RUNNING }

    /** The line lists act as if no line has synced: skeletons, or the offline state. */
    val withholdsLines: Boolean get() = holdLoading || liveStatus == LiveStatus.OFFLINE
}

/** The app gate screens Settings → Developer can force. */
enum class AppGateOverride {
    UPDATE_REQUIRED,
    MAINTENANCE,
    ;

    /** Maintenance shows a sample ETA: the full hour after next. */
    fun screen(now: Instant = Instant.now()): AppGateScreen = when (this) {
        UPDATE_REQUIRED -> AppGateScreen.UpdateRequired
        MAINTENANCE -> AppGateScreen.Maintenance(null, now.truncatedTo(ChronoUnit.HOURS).plus(Duration.ofHours(2)))
    }
}
