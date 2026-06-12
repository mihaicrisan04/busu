import Combine
import ConvexMobile
import CoreLocation
import Foundation

struct Vehicle: Decodable, Identifiable, Equatable {
    let _id: String
    @OptionalConvexInt var vehicleId: Int?
    let label: String?
    @OptionalConvexFloat var latitude: Double?
    @OptionalConvexFloat var longitude: Double?
    let timestamp: String?
    @OptionalConvexFloat var speed: Double?
    @OptionalConvexInt var routeId: Int?
    let tripId: String?
    @OptionalConvexInt var vehicleType: Int?
    let bikeAccessible: String?
    let wheelchairAccessible: String?

    var id: String {
        _id
    }

    var coordinate: CLLocationCoordinate2D? {
        guard let lat = latitude, let lon = longitude else { return nil }
        return CLLocationCoordinate2D(latitude: lat, longitude: lon)
    }

    var typeIcon: String {
        switch vehicleType {
        case 0: return "tram.fill"
        case 3: return "bus.fill"
        case 11: return "bus.fill"
        default: return "bus.fill"
        }
    }
}
