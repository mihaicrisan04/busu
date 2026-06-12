import Foundation
import SwiftData
import SwiftUI

@Model
final class LocalRoute {
    @Attribute(.unique) var routeId: Int
    var agencyId: Int
    var shortName: String
    var longName: String
    var routeType: Int
    var routeColor: String?
    var routeDesc: String?
    var lastSyncedAt: Date

    init(
        routeId: Int,
        agencyId: Int,
        shortName: String,
        longName: String,
        routeType: Int,
        routeColor: String? = nil,
        routeDesc: String? = nil,
        lastSyncedAt: Date = Date()
    ) {
        self.routeId = routeId
        self.agencyId = agencyId
        self.shortName = shortName
        self.longName = longName
        self.routeType = routeType
        self.routeColor = routeColor
        self.routeDesc = routeDesc
        self.lastSyncedAt = lastSyncedAt
    }

    var color: Color {
        guard let hex = routeColor else { return .blue }
        return Color(hex: hex)
    }

    var typeLabel: String {
        switch routeType {
        case 0: return "Tram"
        case 3: return "Bus"
        case 11: return "Trolleybus"
        default: return "Bus"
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
