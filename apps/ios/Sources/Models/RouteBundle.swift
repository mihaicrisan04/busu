import CoreLocation
import Foundation

// Plain Decodable DTOs for action results — actions return plain JSON,
// so no ConvexMobile number wrappers are needed.

struct RouteBundle: Decodable {
    let route: PlainRoute
    let trips: [PlainTrip]
    let activeTrip: PlainTrip?
    let shapes: [TripShape]
    let stops: [PlainStopWithTime]
}

// One direction's polyline. `points` is empty when the client requested
// includeShapes: false (it already has this shape cached).
struct TripShape: Decodable {
    let tripId: String
    let directionId: Int
    let shapeId: String
    let points: [PlainShapePoint]
}

struct PlainRoute: Decodable {
    let _id: String
    let routeId: Int
    let agencyId: Int
    let routeShortName: String
    let routeLongName: String
    let routeType: Int
    let routeColor: String?
    let routeDesc: String?
}

struct PlainTrip: Decodable, Identifiable {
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

struct PlainShapePoint: Decodable {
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

struct PlainStopWithTime: Decodable, Identifiable {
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
