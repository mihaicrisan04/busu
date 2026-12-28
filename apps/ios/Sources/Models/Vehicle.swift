import ConvexMobile
import CoreLocation
import Foundation

/// A row of queries:liveVehicles, and of queries:liveFleet through `LiveFleet`.
/// The backend only emits in-service vehicles with coordinates and a
/// resolvable route, enriched with route identity.
struct Vehicle: Decodable, Identifiable, Equatable {
    let _id: String
    let label: String?
    @ConvexFloat var latitude: Double
    @ConvexFloat var longitude: Double
    let timestamp: String?
    let routeId: Int
    let tripId: String?
    let routeShortName: String
    let routeColor: String?
    let routeType: Int

    var id: String {
        _id
    }

    var coordinate: CLLocationCoordinate2D {
        CLLocationCoordinate2D(latitude: latitude, longitude: longitude)
    }
}
