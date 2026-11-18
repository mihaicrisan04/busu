package com.mihaicrisan.busucluj.feature.map

import com.mihaicrisan.busucluj.data.convex.dto.PlainStop
import com.mihaicrisan.busucluj.data.convex.dto.Vehicle

/** A screen in the map's sheet. Stations and lines push onto each other, and
 *  the map shows what the top one is about. */
sealed interface MapDestination {
    data class Station(val stop: PlainStop) : MapDestination

    data class Line(val selection: RouteSelection) : MapDestination

    val station: PlainStop? get() = (this as? Station)?.stop

    val line: RouteSelection? get() = (this as? Line)?.selection

    /** The screen it opens: a line is one screen whichever of its buses is
     *  picked, and a new one when it's opened on a direction. */
    val screenId: String
        get() = when (this) {
            is Station -> "station-${stop.stopId}"
            is Line -> "line-${selection.routeId}-${selection.direction ?: ""}"
        }
}

/** The buses the map draws: the top screen's. A station whose arrivals haven't
 *  landed yet keeps what the screen under it showed. */
sealed interface MapVehicleFilter {
    data object All : MapVehicleFilter

    data object None : MapVehicleFilter

    data class Line(val routeId: Int) : MapVehicleFilter

    data class Station(val vehicleIds: Set<String>) : MapVehicleFilter

    operator fun invoke(vehicles: List<Vehicle>): List<Vehicle> = when (this) {
        All -> vehicles
        None -> emptyList()
        is Line -> vehicles.filter { it.routeId == routeId }
        is Station -> vehicles.filter { it.id in vehicleIds }
    }

    companion object {
        operator fun invoke(
            hidesVehicles: Boolean,
            path: List<MapDestination>,
            stationVehicleIds: Map<Int, Set<String>>,
        ): MapVehicleFilter {
            if (hidesVehicles) return None
            for (destination in path.asReversed()) {
                when (destination) {
                    is MapDestination.Line -> return Line(destination.selection.routeId)
                    is MapDestination.Station -> stationVehicleIds[destination.stop.stopId]?.let { return Station(it) }
                }
            }
            return All
        }
    }
}
