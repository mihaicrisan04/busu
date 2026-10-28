package com.mihaicrisan.busucluj.feature.schedules

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.mihaicrisan.busucluj.data.TransitDataRepository
import com.mihaicrisan.busucluj.data.local.FavoriteRoute
import com.mihaicrisan.busucluj.data.local.FavoriteRouteDao
import com.mihaicrisan.busucluj.data.local.LocalRoute
import com.mihaicrisan.busucluj.data.local.toFavorite
import com.mihaicrisan.busucluj.data.model.ServiceDay
import com.mihaicrisan.busucluj.devtools.DebugOverrides
import com.mihaicrisan.busucluj.feature.search.NaturalOrder
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** One line in the schedules list, with today's summary once it has arrived. */
@Immutable
data class ScheduleRow(
    val route: LocalRoute,
    val summary: RouteScheduleSummary?,
    val isLoaded: Boolean,
)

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
 * back to the lazy per-line path, which serves the Room cache.
 */
class SchedulesViewModel(
    private val repository: TransitDataRepository,
    private val favorites: FavoriteRouteDao,
) : ViewModel() {
    private val summaries = MutableStateFlow<Map<Int, RouteScheduleSummary>>(emptyMap())
    private val loaded = MutableStateFlow<Set<Int>>(emptySet())
    private val inFlight = mutableSetOf<Int>()
    private var didLoadAll = false

    private val favoriteIds: Flow<Set<Int>> =
        favorites.observeAll().map { rows -> rows.map(FavoriteRoute::routeId).toSet() }

    val uiState: StateFlow<SchedulesUiState> =
        combine(
            repository.routes,
            summaries,
            loaded,
            favoriteIds,
            DebugOverrides.state,
        ) { routes, realSummaries, realLoaded, favIds, override ->
            val now = minutesOfDay()
            val summaryMap = if (override.forceEmpty) emptyMap() else realSummaries
            val order = soonestFirst(summaryMap, now)
            fun isLoaded(route: LocalRoute) = !override.holdLoading && (override.forceEmpty || route.routeId in realLoaded)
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

    /** Drives the countdowns. The list order is not re-sorted on the tick. */
    val nowMinutes: StateFlow<Int> = flow {
        while (true) {
            emit(minutesOfDay())
            delay(60_000L - System.currentTimeMillis() % 60_000L)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), minutesOfDay())

    /**
     * One-shot load of every line's today-summary. An empty result (offline /
     * backend hiccup) marks nothing loaded, so the per-row fallback kicks in.
     */
    fun loadAll() {
        if (didLoadAll) return
        didLoadAll = true
        viewModelScope.launch {
            val rows = repository.fetchDaySchedules(ServiceDay.current().raw)
            if (rows.isEmpty()) {
                didLoadAll = false // retry on the next tab visit
                return@launch
            }
            val byShortName = rows.associateBy { it.routeShortName }
            val routes = repository.routes.value
            summaries.value += routes.mapNotNull { route ->
                byShortName[route.shortName]?.let { route.routeId to it.toSummary() }
            }
            loaded.value += routes.map { it.routeId }
        }
    }

    /**
     * Per-line fallback (cache-first) — only fires for rows the bulk load didn't
     * cover, i.e. when it failed or a route has no matching row yet.
     */
    fun load(route: LocalRoute) {
        val id = route.routeId
        if (id in loaded.value || !inFlight.add(id)) return
        viewModelScope.launch {
            repository.fetchRouteSchedule(route.shortName)
                .firstOrNull { it.serviceDay == ServiceDay.current().raw }
                ?.let { summaries.value += id to it.toSummary() }
            loaded.value += id
            inFlight.remove(id)
        }
    }

    fun toggleFavorite(route: LocalRoute, shapeId: String? = null) {
        viewModelScope.launch {
            favorites.toggle(route.toFavorite(shapeId), isFavorite = route.routeId in uiState.value.favoriteIds)
        }
    }

    companion object {
        fun factory(repository: TransitDataRepository, favorites: FavoriteRouteDao): ViewModelProvider.Factory =
            viewModelFactory { initializer { SchedulesViewModel(repository, favorites) } }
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
