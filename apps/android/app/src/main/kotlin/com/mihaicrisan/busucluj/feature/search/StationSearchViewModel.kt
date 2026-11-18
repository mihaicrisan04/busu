package com.mihaicrisan.busucluj.feature.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.mihaicrisan.busucluj.data.TransitDataRepository
import com.mihaicrisan.busucluj.station.LiveStationsFeed

/** Holds station search's live rows past the screen, so leaving Search and coming back keeps their times. */
class StationSearchViewModel(repository: TransitDataRepository) : ViewModel() {
    val feed = LiveStationsFeed(viewModelScope, repository::stationLines)

    companion object {
        fun factory(repository: TransitDataRepository): ViewModelProvider.Factory =
            viewModelFactory { initializer { StationSearchViewModel(repository) } }
    }
}
