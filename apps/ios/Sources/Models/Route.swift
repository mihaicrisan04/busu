import SwiftUI

/// Sendable snapshot of a `LocalRoute`, safe to hand from `SyncManager` to the UI.
struct Route: Sendable, Hashable, Identifiable {
    let routeId: Int
    let shortName: String
    let longName: String
    let routeType: Int

    var id: Int {
        routeId
    }

    init(local: LocalRoute) {
        routeId = local.routeId
        shortName = local.shortName
        longName = local.longName
        routeType = local.routeType
    }

    init(routeId: Int, shortName: String, longName: String, routeType: Int) {
        self.routeId = routeId
        self.shortName = shortName
        self.longName = longName
        self.routeType = routeType
    }

    var color: Color {
        Color.forLine(routeType: routeType, shortName: shortName)
    }

    var typeLabel: String {
        RouteTypeStyle.label(routeType)
    }
}
