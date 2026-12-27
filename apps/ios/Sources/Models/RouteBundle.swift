import CoreLocation
import Foundation

// Plain Codable DTOs for action results — actions return plain JSON,
// so no ConvexMobile number wrappers are needed. `LineCache` saves them as they are.

struct RouteBundle: Codable, Equatable {
    let route: PlainRoute
    let trips: [PlainTrip]
    let activeTrip: PlainTrip?
    let shapes: [TripShape]
    let stops: [PlainStopWithTime]
}

/// Every direction's route and stops, downloaded together. Shown, saved and
/// replaced as one, so an old route never meets new stops.
struct FullLine: Codable, Equatable {
    /// Carries every direction's polyline.
    let bundle: RouteBundle
    let directionStops: [Int: [PlainStopWithTime]]

    /// No direction lacks its route or its stops: worth saving.
    var hasEveryPart: Bool {
        !bundle.trips.isEmpty && bundle.trips.allSatisfy { trip in
            directionStops[trip.directionId]?.isEmpty == false
                && bundle.shapes.contains { $0.directionId == trip.directionId && !$0.coordinates.isEmpty }
        }
    }

    /// As the backend answers for `tripId`, or for the line itself when that's
    /// nil. nil when the line doesn't run that trip, as far as this copy knows.
    func bundle(for tripId: String?) -> RouteBundle? {
        let trip = if let tripId {
            bundle.trips.first { $0.tripId == tripId }
        } else {
            bundle.trips.first { $0.directionId == 0 } ?? bundle.trips.first
        }
        guard let trip, let stops = directionStops[trip.directionId] else { return nil }
        return RouteBundle(route: bundle.route, trips: bundle.trips, activeTrip: trip, shapes: bundle.shapes, stops: stops)
    }
}

/// One direction's line: a `polyline`, or `points` from a backend that doesn't
/// encode yet. Both are empty when the client requested includeShapes: false
/// (it already has this shape cached).
struct TripShape: Codable, Equatable {
    let tripId: String
    let directionId: Int
    let shapeId: String
    let points: [PlainShapePoint]
    let polyline: EncodedPolyline?

    /// In drawing order; empty when they were skipped.
    var coordinates: [CLLocationCoordinate2D] {
        polyline?.coordinates ?? points.sorted { $0.shapePtSequence < $1.shapePtSequence }.map(\.coordinate)
    }
}

struct PlainRoute: Codable, Equatable {
    let _id: String
    let routeId: Int
    let agencyId: Int
    let routeShortName: String
    let routeLongName: String
    let routeType: Int
    let routeColor: String?
    let routeDesc: String?
}

struct PlainTrip: Codable, Identifiable, Equatable {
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

struct PlainShapePoint: Codable, Equatable {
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

struct PlainStopWithTime: Codable, Identifiable, Hashable {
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

/// Where a live bus is along its line's stops.
enum BusProgress: Equatable {
    /// Standing at a stop, or close enough to it that a passenger would say so.
    case at(Int)
    /// On its way from the stop at `after` to the next one.
    case between(after: Int)

    /// The stop the bus is at or has just left, which is also the leg it's on.
    var leg: Int {
        switch self {
        case let .at(index): index
        case let .between(after): after
        }
    }

    /// The stops behind the bus, the first one included.
    var passedCount: Int {
        switch self {
        case let .at(index): index
        case let .between(after): after + 1
        }
    }
}

extension [PlainStopWithTime] {
    /// The bus snapped onto the straight legs between consecutive stops: the
    /// leg it's closest to says which stops are behind it.
    ///
    /// `previous` is where the same bus was a moment ago. With it the bus
    /// keeps going forward along the legs just ahead while they still fit its
    /// position, and stays at a stop until it's clearly away from it, so a
    /// jittery position or a street the line takes both ways never moves it
    /// back and forth.
    func busProgress(
        at coordinate: CLLocationCoordinate2D, previous: BusProgress? = nil, atStopRadius: Double = 40
    ) -> BusProgress? {
        guard !isEmpty else { return nil }
        guard count > 1 else { return .at(0) }
        let stops = StopOffsets(self, from: coordinate)
        if case let .at(index) = previous, index < count, stops.distance(to: index) <= atStopRadius * BusProgress.leaveStopFactor {
            // unless it's already at the next one, where stops stand close together
            let atNext = index + 1 < count && stops.distance(to: index + 1) <= atStopRadius
            return atNext ? .at(index + 1) : previous
        }
        let leg = stops.leg(continuing: previous)
        // a stop the bus was already past doesn't take it back
        let behind = previous == .between(after: leg.index)
        if !behind, stops.distance(to: leg.index) <= atStopRadius {
            return .at(leg.index)
        }
        if stops.distance(to: leg.index + 1) <= atStopRadius {
            return .at(leg.index + 1)
        }
        if !behind, leg.index == 0, leg.along == 0 {
            return .at(0)
        }
        if leg.index == count - 2, leg.along == 1 {
            return .at(count - 1)
        }
        return .between(after: leg.index)
    }
}

private extension BusProgress {
    /// A bus at a stop stays there until it's this many stop radii away.
    static let leaveStopFactor = 1.5
    /// How many legs past its last one a bus is looked for first.
    static let legsAhead = 2
    /// A bus stays on the legs just ahead unless another leg fits its
    /// position better by more than this many metres.
    static let jumpMargin = 60.0
    /// Two of the legs just ahead this close to each other in distance are
    /// one street taken both ways: the bus is still on the earlier one.
    static let laneMargin = 25.0
}

/// A line's stops in metres east and north of a point, so the point is the origin.
private struct StopOffsets {
    struct Leg {
        let index: Int
        /// How far along the leg the point sits, 0 to 1.
        let along: Double
        let distance: Double
    }

    private let points: [(x: Double, y: Double)]

    init(_ stops: [PlainStopWithTime], from origin: CLLocationCoordinate2D) {
        let metresPerDegree = 111_320.0
        let east = cos(origin.latitude * .pi / 180) * metresPerDegree
        points = stops.map {
            (x: ($0.stopLon - origin.longitude) * east, y: ($0.stopLat - origin.latitude) * metresPerDegree)
        }
    }

    func distance(to stop: Int) -> Double {
        hypot(points[stop].x, points[stop].y)
    }

    /// The leg closest to the point: among the ones just ahead of `previous`
    /// while one of them fits about as well as any, else among them all.
    func leg(continuing previous: BusProgress?) -> Leg {
        let all = closestLeg(in: 0 ..< points.count - 1)
        guard let previous, previous.leg < points.count - 1 else { return all }
        let ahead = (previous.leg ..< Swift.min(previous.leg + BusProgress.legsAhead + 1, points.count - 1)).map(leg)
        let closest = ahead.map(\.distance).min() ?? .greatestFiniteMagnitude
        guard closest <= all.distance + BusProgress.jumpMargin,
              let first = ahead.first(where: { $0.distance <= closest + BusProgress.laneMargin })
        else { return all }
        return first
    }

    private func closestLeg(in legs: Range<Int>) -> Leg {
        legs.map(leg).min { $0.distance < $1.distance } ?? leg(legs.lowerBound)
    }

    private func leg(_ index: Int) -> Leg {
        let a = points[index], b = points[index + 1]
        let dx = b.x - a.x, dy = b.y - a.y
        let lengthSquared = dx * dx + dy * dy
        let along = lengthSquared > 0 ? Swift.min(Swift.max(-(a.x * dx + a.y * dy) / lengthSquared, 0), 1) : 0
        return Leg(index: index, along: along, distance: hypot(a.x + along * dx, a.y + along * dy))
    }
}

typealias RouteGeometry = [String: [CLLocationCoordinate2D]]
