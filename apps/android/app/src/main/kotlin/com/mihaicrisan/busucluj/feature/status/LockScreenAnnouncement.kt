package com.mihaicrisan.busucluj.feature.status

import com.mihaicrisan.busucluj.live.LiveWatch
import com.mihaicrisan.busucluj.live.LiveWatches
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine

/**
 * "On your lock screen" in the map's status slot, for the station that opening
 * its screen just put there. It's gone once dismissed or once that station is
 * off the lock screen. Twin of iOS `LockScreenAnnouncement`.
 */
object LockScreenAnnouncement {
    private val station = MutableStateFlow<LiveWatch.Station?>(null)

    /** The announced station, while it's still the one on the lock screen. */
    val shown: Flow<LiveWatch.Station?> = combine(station, LiveWatches.current, ::stillWatched)

    fun show(station: LiveWatch.Station) {
        this.station.value = station
    }

    /** Only [station]'s own: a pill still leaving never clears the next station's. */
    fun dismiss(station: LiveWatch.Station) {
        this.station.compareAndSet(station, null)
    }
}

internal fun stillWatched(announced: LiveWatch.Station?, current: LiveWatch?): LiveWatch.Station? =
    announced?.takeIf { it.isSameAs(current) }
