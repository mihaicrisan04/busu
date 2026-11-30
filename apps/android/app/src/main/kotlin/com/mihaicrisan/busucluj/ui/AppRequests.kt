package com.mihaicrisan.busucluj.ui

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/** Requests any screen can make of the app's frame. */
object AppRequests {
    private val _stationSearch = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /** Search, on Stations, over whatever is showing; Settings closes for it. */
    val stationSearch: SharedFlow<Unit> = _stationSearch.asSharedFlow()

    fun openStationSearch() {
        _stationSearch.tryEmit(Unit)
    }
}
