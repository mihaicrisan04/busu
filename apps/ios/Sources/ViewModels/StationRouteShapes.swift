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
        var coordinates: RouteGeometry

        var isComplete: Bool {
            shapeIdByTrip.values.allSatisfy { coordinates[$0] != nil }
        }
    }

    private var lines: [Int: Line] = [:]

    func routes(for keys: Set<StationRouteKey>, from repository: TransitDataRepository) async -> [StationRoute] {
        let missing = Set(keys.map(\.routeId)).filter { lines[$0]?.isComplete != true }
        await load(missing, from: repository)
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
        await withTaskGroup(of: (Int, Line)?.self) { group in
            for routeId in routeIds {
                group.addTask {
                    let cached = await repository.cachedShapes(routeId: routeId)
                    guard var bundle = await repository.fetchRouteBundle(
                        routeId: routeId, tripId: nil, includeShapes: cached.isEmpty, includeStops: false
                    ) else { return nil }
                    if !cached.isEmpty, bundle.shapes.contains(where: { cached[$0.shapeId] == nil }) {
                        guard let refreshed = await repository.fetchRouteBundle(
                            routeId: routeId, tripId: nil, includeShapes: true, includeStops: false
                        ) else { return nil }
                        bundle = refreshed
                    }
                    let geometry = await repository.resolveAndCacheGeometry(for: bundle, cached: cached)
                    guard !geometry.isEmpty else { return nil }
                    let trips = bundle.trips.map { ($0.tripId, $0.shapeId) }
                    return (routeId, Line(
                        shapeIdByTrip: Dictionary(trips, uniquingKeysWith: { first, _ in first }),
                        coordinates: geometry
                    ))
                }
            }
            for await case let (routeId, line)? in group {
                lines[routeId] = line
            }
        }
    }
}
