package com.mihaicrisan.busucluj.live

import com.mihaicrisan.busucluj.station.StationTimes
import java.time.Duration
import java.time.Instant
import kotlinx.serialization.Serializable

/** What the lock screen keeps live: a whole station, or one bus on its way to it. */
@Serializable
sealed interface LiveWatch {
    val stopId: Int
    val stopName: String

    /** The next three lines at a station. */
    @Serializable
    data class Station(override val stopId: Int, override val stopName: String) : LiveWatch

    /** One bus, followed until it reaches the station. */
    @Serializable
    data class Bus(
        override val stopId: Int,
        override val stopName: String,
        val vehicleId: String,
        val line: String,
        val routeType: Int,
        val headsign: String,
    ) : LiveWatch

    /** The same station watched, or the same bus followed to the same station. */
    fun isSameAs(other: LiveWatch?): Boolean = when (this) {
        is Station -> other is Station && other.stopId == stopId
        is Bus -> other is Bus && other.stopId == stopId && other.vehicleId == vehicleId
    }

    companion object {
        /** However it goes, a watch stops this long after it started; it can be started again. */
        val MAX_DURATION: Duration = Duration.ofMinutes(30)

        /** A followed bus missing from the list this long has passed, even if it wasn't due. */
        val MISSING_GRACE: Duration = Duration.ofSeconds(60)
    }
}

/**
 * Where a followed bus is: its last sighting, whether it ever reached the
 * station, since when it's been missing from the arrivals, and when the last
 * arrivals came in. Twin of the iOS Live Activity's watch loop.
 */
data class Follow(
    val bus: StationTimes.Live? = null,
    val wasAtStation: Boolean = false,
    val missingSince: Instant? = null,
    val updatedAt: Instant? = null,
) {
    /** What the notification says about the bus. */
    sealed interface Reading {
        /** No arrivals yet. */
        data object Waiting : Reading

        /** Its last sighting is too old to say anything. */
        data object Lost : Reading

        /** At the station, on data fresh enough for live minutes. */
        data object AtStation : Reading

        /** Live minutes, or the estimated clock time once they're a few minutes old. */
        data class Due(val time: StationTimes.Time) : Reading
    }

    /** A new arrivals list, received at [now]: the bus moves on, or goes missing. */
    fun next(arrivals: List<StationTimes.Live>, vehicleId: String, now: Instant): Follow {
        val sighted = arrivals.firstOrNull { it.vehicleId == vehicleId }
            ?: return copy(missingSince = missingSince ?: now, updatedAt = now)
        return Follow(sighted, wasAtStation || sighted.stopsAway == 0, missingSince = null, updatedAt = now)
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

    /** The bus at [now], in the present tense only while its data is fresh. */
    fun reading(now: Instant): Reading {
        val bus = bus ?: return Reading.Waiting
        val time = StationTimes.liveTime(bus, now) ?: return Reading.Lost
        val here = time is StationTimes.Time.Minutes && (time.minutes == 0 || bus.stopsAway == 0)
        return if (here) Reading.AtStation else Reading.Due(time)
    }

    /** The next moment after [now] the bus could read differently or count as arrived. */
    fun nextChange(now: Instant): Instant? = listOfNotNull(
        bus?.let { StationTimes.nextChange(listOf(it), emptyList(), now) },
        missingSince?.plus(LiveWatch.MISSING_GRACE),
        bus?.arrival?.takeIf { missingSince != null },
    ).filter { it.isAfter(now) }.minOrNull()
}
