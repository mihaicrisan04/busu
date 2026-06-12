import Foundation
import SwiftData
import SwiftUI

@Model
final class FavoriteRoute {
    @Attribute(.unique) var routeId: Int
    var shortName: String
    var routeColor: String?
    var routeType: Int
    var shapeId: String?
    var addedAt: Date

    init(
        routeId: Int,
        shortName: String,
        routeColor: String? = nil,
        routeType: Int,
        shapeId: String? = nil,
        addedAt: Date = Date()
    ) {
        self.routeId = routeId
        self.shortName = shortName
        self.routeColor = routeColor
        self.routeType = routeType
        self.shapeId = shapeId
        self.addedAt = addedAt
    }

    var color: Color {
        guard let hex = routeColor else { return .blue }
        return Color(hex: hex)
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
