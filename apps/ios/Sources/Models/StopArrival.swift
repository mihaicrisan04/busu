import SwiftUI

/// One bus approaching a stop, from `queries:stopArrivals` — the list is already
/// sorted by ETA server-side. ETA is a distance-based estimate (the Cluj GTFS has
/// no scheduled stop times), so surface it as such.
struct StopArrival: Decodable, Identifiable, Equatable {
    let vehicleId: String
    let label: String?
    let routeId: Int
    let routeShortName: String
    let routeType: Int
    let routeColor: String?
    let tripId: String
    let headsign: String
    let etaMinutes: Int
    let stopsAway: Int

    var id: String {
        vehicleId
    }

    var color: Color {
        Color.forLine(routeType: routeType, shortName: routeShortName)
    }
}
