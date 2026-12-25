package com.mihaicrisan.busucluj.feature.search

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
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/**
 * Holds station search's live rows and where walks count from past the screen,
 * so leaving Search and coming back keeps their times and Nearby.
 */
class StationSearchViewModel(repository: TransitDataRepository) : ViewModel() {
    val feed = LiveStationsFeed(viewModelScope, repository::stationLines)
    val origin = mutableStateOf<Coordinate?>(null)

    /**
     * The lines stopping at every station, in one batch the repository caches:
     * null until asked, the last ones (or empty) if that failed, asked again on recovery and each
     * time the list shows. Kept past the screen, so coming back never lists the stations no
     * line serves for a moment.
     */
    val stopLines: StateFlow<Map<Int, List<ConnectingRoute>>?> = combine(
        repository.allStops.filter { it.isNotEmpty() },
        repository.recoveryToken,
    ) { stops, _ -> stops }
        .map { stops -> repository.fetchStopRoutes(stops.map { it.stopId }) ?: lastStopLines() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), null)

    private fun lastStopLines(): Map<Int, List<ConnectingRoute>> = stopLines.value.orEmpty()

    companion object {
        fun factory(repository: TransitDataRepository): ViewModelProvider.Factory =
            viewModelFactory { initializer { StationSearchViewModel(repository) } }
    }
}
