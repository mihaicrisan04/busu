import CoreLocation
import Foundation

/// A physical stop, from `actions:getAllStops` — the full reference list (~913),
/// used to draw the map's station layer. Static data, cached in memory for the
/// session.
struct PlainStop: Decodable, Identifiable, Equatable {
    let _id: String
    let stopId: Int
    let stopName: String
    let stopDesc: String?
    let stopLat: Double
    let stopLon: Double
    let locationType: Int?
    let stopCode: String?

    var id: Int {
        stopId
    }

    var coordinate: CLLocationCoordinate2D {
        CLLocationCoordinate2D(latitude: stopLat, longitude: stopLon)
    }

    static func == (lhs: PlainStop, rhs: PlainStop) -> Bool {
        lhs.stopId == rhs.stopId
    }
}
