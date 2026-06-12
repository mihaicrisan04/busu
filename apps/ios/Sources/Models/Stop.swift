import Combine
import ConvexMobile
import CoreLocation
import Foundation

struct Stop: Decodable, Identifiable, Equatable {
    let _id: String
    @ConvexInt var stopId: Int
    let stopName: String
    let stopDesc: String?
    @ConvexFloat var stopLat: Double
    @ConvexFloat var stopLon: Double
    @OptionalConvexInt var locationType: Int?
    let stopCode: String?

    var id: String {
        _id
    }

    var coordinate: CLLocationCoordinate2D {
        CLLocationCoordinate2D(latitude: stopLat, longitude: stopLon)
    }
}

struct StopWithTime: Decodable, Identifiable, Equatable {
    let _id: String
    @ConvexInt var stopId: Int
    let stopName: String
    let stopDesc: String?
    @ConvexFloat var stopLat: Double
    @ConvexFloat var stopLon: Double
    @OptionalConvexInt var locationType: Int?
    let stopCode: String?
    let arrivalTime: String?
    @ConvexInt var sequence: Int

    var id: String {
        _id
    }

    var coordinate: CLLocationCoordinate2D {
        CLLocationCoordinate2D(latitude: stopLat, longitude: stopLon)
    }
}
