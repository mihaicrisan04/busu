import Foundation
import SwiftData
import SwiftUI

@Model
final class FavoriteRoute {
    @Attribute(.unique) var routeId: Int
    var shortName: String
    var routeType: Int
    // unused; kept so the existing store needs no migration
    var routeColor: String?
    var shapeId: String?
    var addedAt: Date

    init(
        routeId: Int,
        shortName: String,
        routeType: Int,
        addedAt: Date = Date()
    ) {
        self.routeId = routeId
        self.shortName = shortName
        self.routeType = routeType
        self.addedAt = addedAt
    }

    var color: Color {
        Color.forLine(routeType: routeType, shortName: shortName)
    }
}
