package com.mihaicrisan.busucluj.live

import com.mihaicrisan.busucluj.station.StationTimes
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.scan
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.flow.transformWhile

/** One station's arrivals and when they came in, which is how fresh they are. */
data class Arrivals(val buses: List<StationTimes.Live>, val at: Instant)

/** What the ongoing notification shows for a watch, up to the frame that ends it. */
sealed interface LiveFrame {
    data class Station(val rows: List<StationTimes.Row>, val updatedAt: Instant?) : LiveFrame

    data class Bus(val reading: Follow.Reading, val progress: Progress?, val updatedAt: Instant?) : LiveFrame

    /** The followed bus [arrived], or the 30 minutes are up. */
    data class Ended(val arrived: Boolean) : LiveFrame

    /** Busu+ ended under the watch: the gift ran out and nothing was bought. */
    data object Locked : LiveFrame

    /** How far a followed bus is between the start of the watch and its arrival. */
    data class Progress(val done: Int, val total: Int)

    companion object {
        fun initial(watch: LiveWatch): LiveFrame = when (watch) {
            is LiveWatch.Station -> Station(emptyList(), null)
            is LiveWatch.Bus -> Bus(Follow.Reading.Waiting, null, null)
        }
    }
}

/** A redraw at least this often, so a followed bus's progress keeps moving. */
private val REDRAW_AT_LEAST: Duration = Duration.ofMinutes(1)

/**
 * The frames of [watch], started at [startedAt]: a new one whenever the
 * arrivals or the timetable change and whenever a row would read differently,
 * until the followed bus arrives or the 30 minutes are up.
 */
fun liveFrames(
    watch: LiveWatch,
    startedAt: Instant,
    arrivals: Flow<Arrivals>,
    timetable: Flow<StationTimes.Timetable?>,
    clock: () -> Instant = Instant::now,
): Flow<LiveFrame> {
    val endsAt = startedAt.plus(LiveWatch.MAX_DURATION)
    val frames = when (watch) {
        is LiveWatch.Station -> combine(arrivals.onStart<Arrivals?> { emit(null) }, timetable.onStart { emit(null) }, ::Pair)
            .redrawn(clock, endsAt) { (latest, saved), now ->
                StationTimes.nextChange(latest?.buses.orEmpty(), saved?.lines.orEmpty(), now)
            }
            .map { (data, now) ->
                val (latest, saved) = data
                if (!now.isBefore(endsAt)) {
                    LiveFrame.Ended(arrived = false)
                } else {
                    LiveFrame.Station(StationTimes.watchRows(latest?.buses.orEmpty(), saved?.lines.orEmpty(), now), latest?.at)
                }
            }
        is LiveWatch.Bus -> arrivals
            .scan(Follow()) { follow, latest -> follow.next(latest.buses, watch.vehicleId, latest.at) }
            .redrawn(clock, endsAt) { follow, now -> follow.nextChange(now) }
            .map { (follow, now) ->
                when {
                    !now.isBefore(endsAt) -> LiveFrame.Ended(arrived = false)
                    follow.hasArrived(now) -> LiveFrame.Ended(arrived = true)
                    else -> LiveFrame.Bus(follow.reading(now), progress(startedAt, follow.bus, now), follow.updatedAt)
                }
            }
    }
    return frames.distinctUntilChanged().transformWhile { frame ->
        emit(frame)
        frame !is LiveFrame.Ended
    }
}

/** [frames] until [entitled] turns false, which ends the watch on [LiveFrame.Locked]. */
fun Flow<LiveFrame>.whileEntitled(entitled: Flow<Boolean>): Flow<LiveFrame> =
    merge(this, entitled.filter { !it }.map { LiveFrame.Locked }).transformWhile { frame ->
        emit(frame)
        frame !is LiveFrame.Ended && frame !is LiveFrame.Locked
    }

/** Each value with the time, again at its next change, at [endsAt] and at least every [REDRAW_AT_LEAST]. */
@OptIn(ExperimentalCoroutinesApi::class)
private fun <T> Flow<T>.redrawn(
    clock: () -> Instant,
    endsAt: Instant,
    nextChange: (T, Instant) -> Instant?,
): Flow<Pair<T, Instant>> = transformLatest { value ->
    while (true) {
        val now = clock()
        emit(value to now)
        val next = listOfNotNull(nextChange(value, now), endsAt.takeIf { it.isAfter(now) }, now.plus(REDRAW_AT_LEAST)).min()
        delay(Duration.between(now, next).toMillis().coerceAtLeast(1))
    }
}

private fun progress(startedAt: Instant, bus: StationTimes.Live?, now: Instant): LiveFrame.Progress? = bus?.let {
    val total = Duration.between(startedAt, it.arrival).seconds.coerceAtLeast(1)
    LiveFrame.Progress(Duration.between(startedAt, now).seconds.coerceIn(0, total).toInt(), total.toInt())
}
