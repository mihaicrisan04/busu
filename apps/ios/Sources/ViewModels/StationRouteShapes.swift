import CoreLocation

/// A line stopping at a station: its trip says which way it goes through.
struct StationRouteKey: Hashable {
    let routeId: Int
    let tripId: String
    let routeType: Int
}

/// One direction of a line through a station, drawn faintly on the map.
struct StationRoute: Equatable {
    let shapeId: String
    let routeType: Int
    let coordinates: [CLLocationCoordinate2D]

    static func == (lhs: Self, rhs: Self) -> Bool {
        lhs.shapeId == rhs.shapeId && lhs.routeType == rhs.routeType
    }
}

/// The routes of a station's lines. Each line's trips and polylines load once
/// a launch, the polylines from the shape cache while they're fresh there.
@MainActor
final class StationRouteShapes {
    private struct Line {
        var shapeIdByTrip: [String: String]
        var coordinates: [String: [CLLocationCoordinate2D]]
    }

    private var lines: [Int: Line] = [:]

    func routes(for keys: Set<StationRouteKey>, from repository: TransitDataRepository) async -> [StationRoute] {
        await load(Set(keys.map(\.routeId)).subtracting(lines.keys), from: repository)
        var routes: [String: StationRoute] = [:]
        for key in keys {
            guard let line = lines[key.routeId],
                  let shapeId = line.shapeIdByTrip[key.tripId],
                  let coordinates = line.coordinates[shapeId], !coordinates.isEmpty
            else { continue }
            routes[shapeId] = StationRoute(shapeId: shapeId, routeType: key.routeType, coordinates: coordinates)
        }
        return routes.values.sorted { $0.shapeId < $1.shapeId }
    }

    private func load(_ routeIds: Set<Int>, from repository: TransitDataRepository) async {
        let bundles = await withTaskGroup(of: RouteBundle?.self) { group in
            for routeId in routeIds {
                group.addTask {
                    // the same "{routeId}_{direction}" probe as a line's screen
                    let cached = await repository.areShapesFresh(["\(routeId)_0", "\(routeId)_1"])
                    return await repository.fetchRouteBundle(routeId: routeId, tripId: nil, includeShapes: !cached)
                }
            }
            return await group.reduce(into: []) { $0.append($1) }
        }
        for case let bundle? in bundles {
            var coordinates: [String: [CLLocationCoordinate2D]] = [:]
            for shape in bundle.shapes {
                coordinates[shape.shapeId] = shape.points.isEmpty
                    ? await repository.getCachedShape(shape.shapeId)
                    : await repository.cacheShape(shape.shapeId, points: shape.points)
            }
            let shapeIdByTrip = bundle.trips.map { ($0.tripId, $0.shapeId) }
            lines[bundle.route.routeId] = Line(
                shapeIdByTrip: Dictionary(shapeIdByTrip, uniquingKeysWith: { first, _ in first }),
                coordinates: coordinates
            )
        }
    }
}
