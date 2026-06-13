import Combine
import ConvexMobile
import CoreLocation
import Foundation

/// Mirrors queries:liveVehicles — the backend only emits in-service vehicles
/// with coordinates and a resolvable route, enriched with route identity.
struct Vehicle: Decodable, Identifiable, Equatable {
    let _id: String
    let label: String?
    @ConvexFloat var latitude: Double
    @ConvexFloat var longitude: Double
    let timestamp: String?
    @OptionalConvexFloat var speed: Double?
    let routeId: Int
    let tripId: String?
    let routeShortName: String
    let routeColor: String?
    let routeType: Int
    let wheelchairAccessible: String?
    let bikeAccessible: String?

    var id: String {
        _id
    }

    var coordinate: CLLocationCoordinate2D {
        CLLocationCoordinate2D(latitude: latitude, longitude: longitude)
    }

    var isWheelchairAccessible: Bool {
        wheelchairAccessible == "WHEELCHAIR_ACCESSIBLE"
    }

    var isBikeAccessible: Bool {
        bikeAccessible == "BIKE_ACCESSIBLE"
    }
}
