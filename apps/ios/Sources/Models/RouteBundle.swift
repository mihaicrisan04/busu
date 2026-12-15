import CoreLocation
import Foundation

// Plain Decodable DTOs for action results — actions return plain JSON,
// so no ConvexMobile number wrappers are needed.

struct RouteBundle: Decodable, Equatable {
    let route: PlainRoute
    let trips: [PlainTrip]
    let activeTrip: PlainTrip?
    let shapes: [TripShape]
    let stops: [PlainStopWithTime]
}

// One direction's polyline. `points` is empty when the client requested
// includeShapes: false (it already has this shape cached).
struct TripShape: Decodable, Equatable {
    let tripId: String
    let directionId: Int
    let shapeId: String
    let points: [PlainShapePoint]
}

struct PlainRoute: Decodable, Equatable {
    let _id: String
    let routeId: Int
    let agencyId: Int
    let routeShortName: String
    let routeLongName: String
    let routeType: Int
    let routeColor: String?
    let routeDesc: String?
}

struct PlainTrip: Decodable, Identifiable, Equatable {
    let _id: String
    let routeId: Int
    let tripId: String
    let tripHeadsign: String
    let directionId: Int
    let blockId: Int?
    let shapeId: String
    let wheelchairAccessible: Int?
    let bikesAllowed: Int?

    var id: String {
        _id
    }
}

struct PlainShapePoint: Decodable, Equatable {
    let _id: String
    let shapeId: String
    let shapePtLat: Double
    let shapePtLon: Double
    let shapePtSequence: Int
    let shapeDistTraveled: Double?

    var coordinate: CLLocationCoordinate2D {
        CLLocationCoordinate2D(latitude: shapePtLat, longitude: shapePtLon)
    }
}

struct PlainStopWithTime: Decodable, Identifiable, Hashable {
    let _id: String
    let stopId: Int
    let stopName: String
    let stopDesc: String?
    let stopLat: Double
    let stopLon: Double
    let locationType: Int?
    let stopCode: String?
    let arrivalTime: String?
    let sequence: Int

    var id: String {
        _id
    }
}

extension [PlainStopWithTime] {
    /// Index of the stop nearest a coordinate (squared lat/lon distance — fine for
    /// the city scale). Used to anchor a live bus on its timeline.
    func nearestIndex(to coordinate: CLLocationCoordinate2D) -> Int? {
        guard !isEmpty else { return nil }
        var best = 0
        var bestDistance = Double.greatestFiniteMagnitude
        for (i, stop) in enumerated() {
            let dLat = stop.stopLat - coordinate.latitude
            let dLon = stop.stopLon - coordinate.longitude
            let d = dLat * dLat + dLon * dLon
            if d < bestDistance {
                bestDistance = d
                best = i
            }
        }
        return best
    }
}

typealias RouteGeometry = [String: [CLLocationCoordinate2D]]
