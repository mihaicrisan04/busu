import CoreLocation

/// What the map draws of the open line: enough to tell a new line from the
/// same one after a bus moved along it.
struct RouteLineSnapshot: Equatable {
    let routeId: Int
    let activeDirection: Int?
    /// Each drawn direction's shape, as a key that changes when its points do.
    let shapeKeys: [Int: String]

    /// Nil while there is nothing to draw: no line, or none of its shapes has points yet.
    init?(routeId: Int?, shapes: [RouteShape]) {
        let drawn = shapes.filter { !$0.coordinates.isEmpty }
        guard let routeId, !drawn.isEmpty else { return nil }
        self.routeId = routeId
        activeDirection = drawn.first(where: \.isActive)?.directionId
        shapeKeys = Dictionary(drawn.map { ($0.directionId, Self.key(for: $0.coordinates)) }) { first, _ in first }
    }

    private static func key(for coordinates: [CLLocationCoordinate2D]) -> String {
        let first = coordinates[0]
        return "\(coordinates.count):\(first.latitude):\(first.longitude)"
    }
}

/// What happened to the drawn line between two passes. A bus moving along the
/// line, a tone flip and a redraw of the screen around the map are all `.none`.
enum RouteLineChange: Equatable {
    case none
    case add
    case remove
    /// Another line, or the same line with other geometry.
    case replace
    case switchDirection
    /// More of the same line arrived: directions whose points loaded later.
    case addDirections(Set<Int>)

    var addsDirections: Bool {
        if case .addDirections = self {
            true
        } else {
            false
        }
    }

    static func between(_ old: RouteLineSnapshot?, _ new: RouteLineSnapshot?) -> RouteLineChange {
        guard let new else { return old == nil ? .none : .remove }
        guard let old else { return .add }
        guard old.routeId == new.routeId else { return .replace }
        if old.shapeKeys == new.shapeKeys {
            return old.activeDirection == new.activeDirection ? .none : .switchDirection
        }
        let added = Set(new.shapeKeys.keys).subtracting(old.shapeKeys.keys)
        let keptAsDrawn = old.shapeKeys.allSatisfy { new.shapeKeys[$0.key] == $0.value }
        let activeStayed = old.activeDirection == new.activeDirection
            || (old.activeDirection == nil && new.activeDirection.map(added.contains) == true)
        return keptAsDrawn && activeStayed ? .addDirections(added) : .replace
    }
}
