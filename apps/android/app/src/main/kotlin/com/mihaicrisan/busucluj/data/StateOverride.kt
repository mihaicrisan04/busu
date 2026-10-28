package com.mihaicrisan.busucluj.data

import androidx.compose.runtime.Immutable

/**
 * A loading, empty, night or offline state pinned in place so it can be
 * reviewed on a device. Only debug builds can set one (Settings → Developer);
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
) {
    val forcedStatus: LiveStatus? get() = liveStatus ?: LiveStatus.LOADING.takeIf { holdLoading }

    /** Station arrivals stay skeletons. */
    val holdsArrivals: Boolean get() = forcedStatus == LiveStatus.LOADING

    /** Station arrivals read as none. */
    val hidesArrivals: Boolean get() = forceEmpty || forcedStatus == LiveStatus.ASLEEP || forcedStatus == LiveStatus.OFFLINE

    /** No live bus on the map. */
    val hidesVehicles: Boolean get() = forcedStatus.let { it != null && it != LiveStatus.RUNNING }

    /** The line lists act as if no line has synced: skeletons, or the offline state. */
    val withholdsLines: Boolean get() = holdLoading || liveStatus == LiveStatus.OFFLINE
}
