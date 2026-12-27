package com.mihaicrisan.busucluj.feature.search

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.mihaicrisan.busucluj.data.TransitDataRepository
import com.mihaicrisan.busucluj.data.convex.dto.ConnectingRoute
import com.mihaicrisan.busucluj.data.model.Coordinate
import com.mihaicrisan.busucluj.station.LiveStationsFeed
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/** Every station A to Z, with the [lines] its results were made from: null until those are read, empty if that failed. */
@Immutable
class StationList(val results: List<StationResult>, val lines: Map<Int, List<ConnectingRoute>>?)

/**
 * Holds station search's live rows and where walks count from past the screen,
 * so leaving Search and coming back keeps their times and Nearby.
 */
class StationSearchViewModel(
    repository: TransitDataRepository,
    /** Where the names are folded and sorted, off the main thread. */
    indexing: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {
    val feed = LiveStationsFeed(viewModelScope, repository::stationLines)
    val origin = mutableStateOf<Coordinate?>(null)

    /**
     * The lines stopping at every station, in one batch the repository caches:
     * null until asked, the last ones (or empty) if that failed, asked again on recovery and each
     * time the list shows. Kept past the screen, so coming back never lists the stations no
     * line serves for a moment.
     */
    private val stopLines: StateFlow<Map<Int, List<ConnectingRoute>>?> = combine(
        repository.allStops.filter { it.isNotEmpty() },
        repository.recoveryToken,
    ) { stops, _ -> stops }
        .map { stops -> repository.fetchStopRoutes(stops.map { it.stopId }) ?: lastStopLines() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), null)

    private fun lastStopLines(): Map<Int, List<ConnectingRoute>> = stopLines.value.orEmpty()

    /** Kept past the screen, so the names are folded once per stop list. */
    private val index: StateFlow<List<FoldedStop>?> = repository.allStops
        .filter { it.isNotEmpty() }
        .map { StationMatching.index(it) }
        .flowOn(indexing)
        .stateIn(viewModelScope, SharingStarted.Lazily, null)

    /** Null until the first index is ready. */
    val stations: StateFlow<StationList?> = combine(index.filterNotNull(), stopLines) { index, lines ->
        StationList(StationMatching.results(index, lines.orEmpty()), lines)
    }
        .flowOn(indexing)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), null)

    companion object {
        fun factory(repository: TransitDataRepository): ViewModelProvider.Factory =
            viewModelFactory { initializer { StationSearchViewModel(repository) } }
    }
}
