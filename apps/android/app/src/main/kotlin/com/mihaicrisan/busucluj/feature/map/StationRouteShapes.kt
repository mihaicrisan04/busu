package com.mihaicrisan.busucluj.feature.map

import com.mihaicrisan.busucluj.data.TransitDataRepository
import com.mihaicrisan.busucluj.data.convex.dto.RouteBundle
import com.mihaicrisan.busucluj.data.model.Coordinate
import com.mihaicrisan.busucluj.data.model.StationLine
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

/** A line stopping at a station: its trip says which way it goes through. */
data class StationRouteKey(val routeId: Int, val tripId: String, val routeType: Int)

/** One direction of a line through a station, drawn faintly on the map. */
data class StationRoute(val shapeId: String, val routeType: Int, val coordinates: List<Coordinate>)

/** The lines a station's rows show, as the keys of their routes, while [shown]
 *  (Settings' "Lines on the map"); none, and nothing read, while it's off. */
@OptIn(ExperimentalCoroutinesApi::class)
fun TransitDataRepository.stationRouteKeys(stopId: Int, shown: Flow<Boolean>): Flow<Set<StationRouteKey>> =
    shown.distinctUntilChanged().flatMapLatest { on ->
        if (on) {
            stationLines(stopId).filterNotNull().map { lines -> lines.mapTo(HashSet(), StationLine::routeKey) }
        } else {
            flowOf(emptySet())
        }
    }.distinctUntilChanged()

private val StationLine.routeKey get() = StationRouteKey(routeId, tripId, routeType)

/**
 * The routes of a station's lines. Each line's trips and polylines load once a
 * launch, the polylines from the shape cache while they're fresh there; a line
 * that failed to load is asked again the next time. Call it from the main
 * thread. Twin of iOS `StationRouteShapes`.
 */
class StationRouteShapes(private val repository: TransitDataRepository) {
    private class Line(val shapeIdByTrip: Map<String, String>, val coordinates: Map<String, List<Coordinate>>)

    private val lines = mutableMapOf<Int, Line>()

    /** One route per shape through the station, however many trips run it. */
    suspend fun routes(keys: Set<StationRouteKey>): List<StationRoute> {
        load(keys.mapTo(HashSet()) { it.routeId } - lines.keys)
        return keys.mapNotNull { key ->
            val line = lines[key.routeId] ?: return@mapNotNull null
            val shapeId = line.shapeIdByTrip[key.tripId] ?: return@mapNotNull null
            val coordinates = line.coordinates[shapeId]?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            StationRoute(shapeId, key.routeType, coordinates)
        }.distinctBy { it.shapeId }.sortedBy { it.shapeId }
    }

    private suspend fun load(routeIds: Set<Int>) = coroutineScope {
        routeIds.map { routeId -> async { routeId to load(routeId) } }.awaitAll()
            .forEach { (routeId, line) -> if (line != null) lines[routeId] = line }
    }

    private suspend fun load(routeId: Int): Line? {
        // the same "{routeId}_{direction}" probe as a line's screen
        val fresh = repository.areShapesFresh(listOf("${routeId}_0", "${routeId}_1"))
        var bundle = repository.fetchRouteBundle(routeId, includeShapes = !fresh) ?: return null
        var coordinates = coordinates(bundle)
        // the probe guessed wrong: points were skipped but aren't cached either
        if (fresh && coordinates.values.any { it.isEmpty() }) {
            bundle = repository.fetchRouteBundle(routeId, includeShapes = true) ?: return null
            coordinates = coordinates(bundle)
        }
        return Line(bundle.trips.associate { it.tripId to it.shapeId }, coordinates)
    }

    private suspend fun coordinates(bundle: RouteBundle) =
        bundle.shapes.associate { it.shapeId to repository.shapeCoordinates(it) }
}
