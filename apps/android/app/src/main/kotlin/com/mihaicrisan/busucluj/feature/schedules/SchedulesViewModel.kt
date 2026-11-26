package com.mihaicrisan.busucluj.feature.schedules

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.mihaicrisan.busucluj.data.LoadState
import com.mihaicrisan.busucluj.data.SharedLoad
import com.mihaicrisan.busucluj.data.TransitDataRepository
import com.mihaicrisan.busucluj.data.convex.dto.PlainSchedule
import com.mihaicrisan.busucluj.data.local.FavoriteRoute
import com.mihaicrisan.busucluj.data.local.FavoriteRouteDao
import com.mihaicrisan.busucluj.data.local.LocalRoute
import com.mihaicrisan.busucluj.data.local.toFavorite
import com.mihaicrisan.busucluj.data.model.ServiceDay
import com.mihaicrisan.busucluj.data.model.StationLine
import com.mihaicrisan.busucluj.data.prefs.FavoriteStation
import com.mihaicrisan.busucluj.devtools.DebugOverrides
import com.mihaicrisan.busucluj.feature.search.NaturalOrder
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** One line in the schedules list, with today's summary once it has arrived. */
@Immutable
data class ScheduleRow(
    val route: LocalRoute,
    val summary: RouteScheduleSummary?,
    val isLoaded: Boolean,
)

/** A starred station on the board, with its lines once they've loaded. */
@Immutable
data class StationRow(val station: FavoriteStation, val lines: List<StationLine>?)

@Immutable
data class SchedulesUiState(
    val favorites: List<ScheduleRow> = emptyList(),
    val running: List<ScheduleRow> = emptyList(),
    val notRunning: List<ScheduleRow> = emptyList(),
    val favoriteIds: Set<Int> = emptySet(),
    val isLoadingRoutes: Boolean = true,
)

/**
 * Backs the schedules list: one bulk fetch of today's rows for every line
 * (replacing ~170 per-line calls). When the bulk fetch fails (offline), rows fall
 * back to the lazy per-line path, which serves the Room cache. Whatever failed
 * loads again on recovery. It also holds the starred stations' live feeds, so a
 * lazy row scrolling in and out never opens and closes its station's subscription.
 */
class SchedulesViewModel(
    private val repository: TransitDataRepository,
    private val favorites: FavoriteRouteDao,
    favoriteStations: Flow<List<FavoriteStation>>,
) : ViewModel() {
    /** Today's summary per line short name from the bulk fetch; null until it succeeds. */
    private val daySummaries = MutableStateFlow<Map<String, RouteScheduleSummary>?>(null)

    /** Per-line fallback results by route id; a null summary means no service today. */
    private val lineSummaries = MutableStateFlow<Map<Int, RouteScheduleSummary?>>(emptyMap())
    private val bulkLoad = SharedLoad(viewModelScope)
    private val inFlight = mutableSetOf<Int>()

    /** Rows showing the backend's timetable, not just the cached one. */
    private val refreshed = mutableSetOf<Int>()

    /** Rows whose fallback fetch failed, retried on recovery. */
    private val failedRows = mutableMapOf<Int, LocalRoute>()

    init {
        viewModelScope.launch {
            repository.recoveryToken.drop(1).collect {
                loadAll()
                failedRows.values.toList().forEach(::load)
            }
        }
    }

    private val favoriteIds: Flow<Set<Int>> =
        favorites.observeAll().map { rows -> rows.map(FavoriteRoute::routeId).toSet() }

    val uiState: StateFlow<SchedulesUiState> =
        combine(
            repository.routes,
            daySummaries,
            lineSummaries,
            favoriteIds,
            DebugOverrides.state,
        ) { routes, day, lines, favIds, override ->
            val now = minutesOfDay()
            val summaryMap = if (override.forceEmpty) {
                emptyMap()
            } else {
                routes.mapNotNull { route ->
                    (day?.get(route.shortName) ?: lines[route.routeId])?.let { route.routeId to it }
                }.toMap()
            }
            val order = soonestFirst(summaryMap, now)
            fun isLoaded(route: LocalRoute) =
                !override.holdLoading && (override.forceEmpty || day != null || route.routeId in lines)
            fun rows(source: List<LocalRoute>) = source
                .sortedWith(order)
                .map { ScheduleRow(it, summaryMap[it.routeId], isLoaded(it)) }
            val listed = if (override.forceEmpty) emptySet() else favIds
            val (notRunning, running) = rows(routes.filter { it.routeId !in listed }).partition { it.isDone(now) }
            SchedulesUiState(
                favorites = rows(routes.filter { it.routeId in listed }),
                running = running,
                notRunning = notRunning,
                favoriteIds = favIds,
                isLoadingRoutes = routes.isEmpty() || override.withholdsLines,
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SchedulesUiState())

    /** Starred stations, newest first, each subscribed for as long as the board is on screen. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val stations: StateFlow<List<StationRow>> =
        combine(favoriteStations, DebugOverrides.state) { stations, override ->
            if (override.forceEmpty) emptyList() else stations
        }
            .distinctUntilChanged()
            .flatMapLatest { listed ->
                if (listed.isEmpty()) {
                    flowOf(emptyList())
                } else {
                    combine(listed.map { station -> repository.stationLines(station.stopId).map { StationRow(station, it) } }) {
                        it.toList()
                    }
                }
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Drives the countdowns. The list order is not re-sorted on the tick. */
    val nowMinutes: StateFlow<Int> = flow {
        while (true) {
            emit(minutesOfDay())
            delay(60_000L - System.currentTimeMillis() % 60_000L)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), minutesOfDay())

    /**
     * One load of every line's today-summary, rerun on the next tab visit and on
     * recovery until it succeeds. A failed or empty result marks nothing loaded,
     * so the per-row fallback kicks in.
     */
    fun loadAll() {
        if (bulkLoad.state.value == LoadState.LOADED) return
        viewModelScope.launch {
            bulkLoad.run {
                val rows = repository.fetchDaySchedules(ServiceDay.current().raw)
                if (rows.isNullOrEmpty()) return@run false
                daySummaries.value = rows.associateBy({ it.routeShortName }, { it.toSummary() })
                true
            }
        }
    }

    /**
     * Per-line fallback — only fires while the bulk load hasn't succeeded. Shows
     * the cached timetable right away, then the current one; a failed fetch is
     * retried on recovery, and with nothing cached leaves the row unloaded until then.
     */
    fun load(route: LocalRoute) {
        val id = route.routeId
        if (daySummaries.value != null || id in refreshed || !inFlight.add(id)) return
        viewModelScope.launch {
            try {
                val cached = repository.cachedRouteSchedule(route.shortName)
                if (cached.isNotEmpty()) show(cached, id)
                val rows = repository.fetchRouteSchedule(route.shortName)
                if (rows == null) {
                    failedRows[id] = route
                } else {
                    failedRows.remove(id)
                    show(rows, id)
                    refreshed += id
                }
            } finally {
                inFlight.remove(id)
            }
        }
    }

    private fun show(rows: List<PlainSchedule>, routeId: Int) {
        val today = rows.firstOrNull { it.serviceDay == ServiceDay.current().raw }
        lineSummaries.update { it + (routeId to today?.toSummary()) }
    }

    fun toggleFavorite(route: LocalRoute, shapeId: String? = null) {
        viewModelScope.launch {
            favorites.toggle(route.toFavorite(shapeId), isFavorite = route.routeId in uiState.value.favoriteIds)
        }
    }

    companion object {
        fun factory(
            repository: TransitDataRepository,
            favorites: FavoriteRouteDao,
            favoriteStations: Flow<List<FavoriteStation>>,
        ): ViewModelProvider.Factory =
            viewModelFactory { initializer { SchedulesViewModel(repository, favorites, favoriteStations) } }
    }
}

/**
 * Finished for the day (or no timetable) — folds behind the "Not running today"
 * toggle. Unloaded lines count as running so the board doesn't jump while
 * summaries stream in.
 */
private fun ScheduleRow.isDone(now: Int): Boolean =
    isLoaded && summary?.directions.orEmpty().none { it.next(now) != null }

/**
 * Soonest next departure first; lines with nothing left today (or no service)
 * sink to the bottom. Natural order within ties, so the order is stable before
 * summaries load and among the sunk rows.
 */
private fun soonestFirst(
    summaries: Map<Int, RouteScheduleSummary>,
    now: Int,
): Comparator<LocalRoute> = compareBy<LocalRoute> { route ->
    summaries[route.routeId]?.directions
        ?.mapNotNull { it.next(now)?.minutesOfDay }
        ?.minOrNull() ?: Int.MAX_VALUE
}.thenBy(NaturalOrder) { it.shortName }
