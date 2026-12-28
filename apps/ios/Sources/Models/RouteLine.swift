import CoreLocation

/// What the map draws of the open line: enough to tell a new line from the
/// same one after a bus moved along it.
struct RouteLineSnapshot: Equatable {
    let routeId: Int
    let activeDirection: Int?
    /// Each drawn direction's shape, as a key that changes when its points do.
    let shapeKeys: [Int: Int]

    /// Nil while there is nothing to draw: no line, or none of its shapes has points yet.
    init?(routeId: Int?, shapes: [RouteShape]) {
        let drawn = shapes.filter { !$0.coordinates.isEmpty }
        guard let routeId, !drawn.isEmpty else { return nil }
        self.routeId = routeId
        activeDirection = drawn.first(where: \.isActive)?.directionId
        shapeKeys = Dictionary(drawn.map { ($0.directionId, Self.key(for: $0.coordinates)) }) { first, _ in first }
    }

    /// Over every point: a detour can keep a line's start and number of points.
    private static func key(for coordinates: [CLLocationCoordinate2D]) -> Int {
        var hasher = Hasher()
        for point in coordinates {
            hasher.combine(point.latitude)
            hasher.combine(point.longitude)
        }
        return hasher.finalize()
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

/// How far out the map is, for the open line: its width, its arrows and their
/// spacing step down together so the line stays light at city zoom.
enum RouteLineZoom: Equatable {
    case city, district, street

    init(metersPerPoint: Double) {
        self = switch metersPerPoint {
        case ..<5: .street
        case ..<15: .district
        default: .city
        }
    }

    /// The step for a map that was at `self`: it has to move a little past a
    /// cut-off to change, so one resting on a cut-off does not flicker.
    func moved(to metersPerPoint: Double) -> RouteLineZoom {
        let slack = 1.1
        let candidates = [metersPerPoint / slack, metersPerPoint * slack].map(RouteLineZoom.init(metersPerPoint:))
        return candidates.contains(self) ? self : RouteLineZoom(metersPerPoint: metersPerPoint)
    }

    var upcomingWidth: CGFloat {
        pick(city: 10, district: 14, street: 18)
    }

    var traveledWidth: CGFloat {
        pick(city: 4.5, district: 6, street: 7.5)
    }

    var inactiveWidth: CGFloat {
        pick(city: 3, district: 3.5, street: 4)
    }

    var arrowSize: CGFloat {
        pick(city: 7, district: 9, street: 11)
    }

    /// In proportion to the arrow, as Android scales one drawn chevron.
    var arrowStroke: CGFloat {
        arrowSize * 2 / 11
    }

    var arrowSpacing: CGFloat {
        pick(city: 96, district: 76, street: 62)
    }

    private func pick(city: CGFloat, district: CGFloat, street: CGFloat) -> CGFloat {
        switch self {
        case .city: city
        case .district: district
        case .street: street
        }
    }
}
