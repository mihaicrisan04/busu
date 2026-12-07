package com.mihaicrisan.busucluj.feature.tips

import java.time.Duration
import java.time.Instant
import kotlinx.serialization.Serializable

/** The short tips that teach what riders don't find by themselves (BUSU-156). Twin of iOS `AppTips`. */
enum class AppTip { POSITION_AGE, DIRECTION, FAVORITE, STATIONS, WIDGET, LOCK_SCREEN }

/** What the tips remember between launches; [lastShownAt] in epoch millis. */
@Serializable
data class TipState(
    val linesOpened: Int = 0,
    val stationsOpened: Int = 0,
    val favoritesAdded: Int = 0,
    val stationsStarred: Int = 0,
    /** Read (tapped, or up for [TipRules.READ_TIME]) or their action done: they never show again. */
    val retired: Set<AppTip> = emptySet(),
    val lastShownAt: Long? = null,
)

/**
 * This launch: onboarding finished, opened for one thing (a widget, a notification, a link), the tip up now,
 * and whether the direction tip was already retired when the line on show was opened.
 */
data class TipSession(
    val onboarded: Boolean = false,
    val quiet: Boolean = false,
    val showing: AppTip? = null,
    val directionDoneOnOpen: Boolean = false,
)

/** When a tip may show: one at a time, at most one an hour (not in [debug] builds), each once. */
object TipRules {
    val GAP: Duration = Duration.ofHours(1)

    /** On screen this long, a tip counts as read. */
    val READ_TIME: Duration = Duration.ofSeconds(2)

    fun mayShow(tip: AppTip, state: TipState, session: TipSession, now: Instant, debug: Boolean): Boolean {
        if (!session.onboarded || session.quiet || session.showing != null || tip in state.retired) return false
        val last = state.lastShownAt
        if (!debug && last != null && now.toEpochMilli() - last < GAP.toMillis()) return false
        return when (tip) {
            AppTip.POSITION_AGE, AppTip.DIRECTION, AppTip.LOCK_SCREEN -> true
            AppTip.FAVORITE -> state.linesOpened >= 2 && state.favoritesAdded == 0
            AppTip.STATIONS -> state.linesOpened >= 3 && state.stationsOpened == 0
            AppTip.WIDGET -> state.stationsStarred >= 1
        }
    }

    fun eligible(state: TipState, session: TipSession, now: Instant, debug: Boolean): Set<AppTip> =
        AppTip.entries.filterTo(mutableSetOf()) { mayShow(it, state, session, now, debug) }

    /**
     * The timetable's swap and star buttons sit side by side, so a visit to a line teaches one of them:
     * the direction first, the star on a visit that opened with the direction done, or on a line with no swap.
     */
    fun lineActionTip(hasSwap: Boolean, session: TipSession): AppTip =
        if (hasSwap && !session.directionDoneOnOpen) AppTip.DIRECTION else AppTip.FAVORITE

    fun lineOpened(state: TipState) = state.copy(linesOpened = state.linesOpened + 1)

    fun lineVisitStarted(state: TipState, session: TipSession) =
        session.copy(directionDoneOnOpen = AppTip.DIRECTION in state.retired)

    fun directionChanged(state: TipState) = state.copy(retired = state.retired + AppTip.DIRECTION)

    fun stationOpened(state: TipState) =
        state.copy(stationsOpened = state.stationsOpened + 1, retired = state.retired + AppTip.STATIONS)

    fun favoriteAdded(state: TipState, station: Boolean) = state.copy(
        favoritesAdded = state.favoritesAdded + 1,
        stationsStarred = state.stationsStarred + if (station) 1 else 0,
        retired = state.retired + AppTip.FAVORITE,
    )

    fun shown(state: TipState, now: Instant) = state.copy(lastShownAt = now.toEpochMilli())

    /** [tip] went down: read (tapped, or up for [READ_TIME]) it retires; a glimpse leaves it to show again. */
    fun closed(state: TipState, tip: AppTip, now: Instant, tapped: Boolean): TipState {
        val upFor = state.lastShownAt?.let { Duration.ofMillis(now.toEpochMilli() - it) }
        val read = tapped || upFor == null || upFor >= READ_TIME
        return if (read) state.copy(retired = state.retired + tip) else state
    }

    /** What a rider did before tips existed counts too. */
    fun riderAlreadyHas(state: TipState, favoriteLines: Boolean, favoriteStations: Boolean): TipState {
        var next = state
        if (favoriteLines) next = next.copy(retired = next.retired + AppTip.FAVORITE)
        if (favoriteStations) {
            next = next.copy(retired = next.retired + AppTip.STATIONS, stationsStarred = maxOf(next.stationsStarred, 1))
        }
        return next
    }
}
