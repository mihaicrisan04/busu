import SwiftUI

/// Sendable snapshot of a `LocalRoute`, safe to hand from `SyncManager` to the UI.
struct Route: Sendable, Hashable, Identifiable {
    let routeId: Int
    let shortName: String
    let longName: String
    let routeType: Int
    let routeColor: String?

    var id: Int {
        routeId
    }

    init(local: LocalRoute) {
        routeId = local.routeId
        shortName = local.shortName
        longName = local.longName
        routeType = local.routeType
        routeColor = local.routeColor
    }

    init(routeId: Int, shortName: String, longName: String, routeType: Int, routeColor: String? = nil) {
        self.routeId = routeId
        self.shortName = shortName
        self.longName = longName
        self.routeType = routeType
        self.routeColor = routeColor
    }

    var color: Color {
        Color.forLine(routeType: routeType, shortName: shortName)
    }

    var typeLabel: String {
        switch routeType {
        case 0: return String(localized: "Tram")
        case 3: return String(localized: "Bus")
        case 11: return String(localized: "Trolleybus")
        default: return String(localized: "Bus")
        }
    }

    var typeIcon: String {
        switch routeType {
        case 0: return "tram.fill"
        case 3: return "bus.fill"
        case 11: return "bus.fill"
        default: return "bus.fill"
        }
    }
}
