package com.mihaicrisan.busucluj.live

import com.mihaicrisan.busucluj.station.StationTimes
import java.time.Duration
import java.time.Instant

/** What the lock screen keeps live: a whole station, or one bus on its way to it. */
sealed interface LiveWatch {
    val stopId: Int
    val stopName: String

    /** The next three lines at a station. */
    data class Station(override val stopId: Int, override val stopName: String) : LiveWatch

    /** One bus, followed until it reaches the station. */
    data class Bus(
        override val stopId: Int,
        override val stopName: String,
        val vehicleId: String,
        val line: String,
        val routeType: Int,
        val headsign: String,
    ) : LiveWatch

    companion object {
        /** However it goes, a watch stops this long after it started; it can be started again. */
        val MAX_DURATION: Duration = Duration.ofMinutes(30)

        /** A followed bus missing from the list this long has passed, even if it wasn't due. */
        val MISSING_GRACE: Duration = Duration.ofSeconds(60)
    }
}

/**
 * Where a followed bus is: its last sighting, whether it ever reached the
 * station, and since when it's been missing from the arrivals. Twin of the iOS
 * Live Activity's watch loop.
 */
data class Follow(
    val bus: StationTimes.Live? = null,
    val wasAtStation: Boolean = false,
    val missingSince: Instant? = null,
) {
    /** A new arrivals list: the bus moves on, or goes missing. */
    fun next(arrivals: List<StationTimes.Live>, vehicleId: String, now: Instant): Follow {
        val sighted = arrivals.firstOrNull { it.vehicleId == vehicleId }
            ?: return copy(missingSince = missingSince ?: now)
        return Follow(sighted, wasAtStation || sighted.stopsAway == 0, missingSince = null)
    }

    /**
     * The bus is done once it's gone from the list after reaching the station or
     * its time, or has been missing longer than a sync hiccup.
     */
    fun hasArrived(now: Instant): Boolean {
        val missing = missingSince ?: return false
        val due = bus?.arrival?.let { !it.isAfter(now) } ?: false
        return wasAtStation || due || Duration.between(missing, now) >= LiveWatch.MISSING_GRACE
    }
}
