package com.mihaicrisan.busucluj.data.model

import com.mihaicrisan.busucluj.data.convex.dto.PlainStopWithTime
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot

/** Where a live bus is along its line's stops. Twin of iOS `BusProgress`. */
sealed interface BusProgress {
    /** Standing at a stop, or close enough to it that a passenger would say so. */
    data class At(val index: Int) : BusProgress

    /** On its way from the stop at [after] to the next one. */
    data class Between(val after: Int) : BusProgress

    /** The stop the bus is at or has just left, which is also the leg it's on. */
    val leg: Int
        get() = when (this) {
            is At -> index
            is Between -> after
        }

    /** The stops behind the bus, the first one included. */
    val passedCount: Int
        get() = when (this) {
            is At -> index
            is Between -> after + 1
        }
}

/** A bus at a stop stays there until it's this many stop radii away. */
private const val LEAVE_STOP_FACTOR = 1.5

/** How many legs past its last one a bus is looked for first. */
private const val LEGS_AHEAD = 2

/** A bus stays on the legs just ahead unless another leg fits its position better by more than this many metres. */
private const val JUMP_MARGIN = 60.0

/** Two of the legs just ahead this close to each other in distance are one street taken both ways: the bus is still on the earlier one. */
private const val LANE_MARGIN = 25.0

/**
 * The bus snapped onto the straight legs between consecutive stops: the leg it's closest to says which stops are
 * behind it. With [previous], where the same bus was a moment ago, it keeps going forward along the legs just ahead
 * while they still fit, and stays at a stop until it's clearly away from it, so a jittery position or a street the
 * line takes both ways never moves it back and forth.
 */
fun List<PlainStopWithTime>.busProgress(
    at: Coordinate,
    previous: BusProgress? = null,
    atStopRadius: Double = 40.0,
): BusProgress? {
    if (isEmpty()) return null
    if (size == 1) return BusProgress.At(0)
    val stops = StopOffsets(this, at)
    if (previous is BusProgress.At && previous.index < size &&
        stops.distance(previous.index) <= atStopRadius * LEAVE_STOP_FACTOR
    ) {
        // unless it's already at the next one, where stops stand close together
        val atNext = previous.index + 1 < size && stops.distance(previous.index + 1) <= atStopRadius
        return if (atNext) BusProgress.At(previous.index + 1) else previous
    }
    val leg = stops.leg(continuing = previous)
    // a stop the bus was already past doesn't take it back
    val behind = previous == BusProgress.Between(leg.index)
    return when {
        !behind && stops.distance(leg.index) <= atStopRadius -> BusProgress.At(leg.index)
        stops.distance(leg.index + 1) <= atStopRadius -> BusProgress.At(leg.index + 1)
        !behind && leg.index == 0 && leg.along == 0.0 -> BusProgress.At(0)
        leg.index == size - 2 && leg.along == 1.0 -> BusProgress.At(size - 1)
        else -> BusProgress.Between(leg.index)
    }
}

/** A line's stops in metres east and north of a point, so the point is the origin. */
private class StopOffsets(stops: List<PlainStopWithTime>, origin: Coordinate) {
    class Leg(val index: Int, val along: Double, val distance: Double)

    private val x: DoubleArray
    private val y: DoubleArray

    init {
        val metresPerDegree = 111_320.0
        val east = cos(origin.latitude * PI / 180) * metresPerDegree
        x = DoubleArray(stops.size) { (stops[it].stopLon - origin.longitude) * east }
        y = DoubleArray(stops.size) { (stops[it].stopLat - origin.latitude) * metresPerDegree }
    }

    fun distance(stop: Int): Double = hypot(x[stop], y[stop])

    /** The leg closest to the point: among the ones just ahead of [previous] while one fits about as well as any, else among them all. */
    fun leg(continuing: BusProgress?): Leg {
        val last = x.size - 1
        val all = closestLeg(0 until last)
        if (continuing == null || continuing.leg >= last) return all
        val ahead = (continuing.leg until minOf(continuing.leg + LEGS_AHEAD + 1, last)).map(::leg)
        val closest = ahead.minOf { it.distance }
        if (closest > all.distance + JUMP_MARGIN) return all
        return ahead.firstOrNull { it.distance <= closest + LANE_MARGIN } ?: all
    }

    private fun closestLeg(legs: IntRange): Leg = legs.map(::leg).minBy { it.distance }

    private fun leg(index: Int): Leg {
        val ax = x[index]
        val ay = y[index]
        val dx = x[index + 1] - ax
        val dy = y[index + 1] - ay
        val lengthSquared = dx * dx + dy * dy
        val along = if (lengthSquared > 0) (-(ax * dx + ay * dy) / lengthSquared).coerceIn(0.0, 1.0) else 0.0
        return Leg(index, along, hypot(ax + along * dx, ay + along * dy))
    }
}
