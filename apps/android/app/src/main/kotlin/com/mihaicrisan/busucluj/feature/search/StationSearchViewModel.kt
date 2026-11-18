package com.mihaicrisan.busucluj.feature.search

import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.mihaicrisan.busucluj.data.TransitDataRepository
import com.mihaicrisan.busucluj.data.model.Coordinate
import com.mihaicrisan.busucluj.station.LiveStationsFeed

/**
 * Holds station search's live rows and where walks count from past the screen,
 * so leaving Search and coming back keeps their times and Nearby.
 */
class StationSearchViewModel(repository: TransitDataRepository) : ViewModel() {
    val feed = LiveStationsFeed(viewModelScope, repository::stationLines)
    val origin = mutableStateOf<Coordinate?>(null)

    companion object {
        fun factory(repository: TransitDataRepository): ViewModelProvider.Factory =
            viewModelFactory { initializer { StationSearchViewModel(repository) } }
    }
}
