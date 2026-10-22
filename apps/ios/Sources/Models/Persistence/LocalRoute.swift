import Foundation
import SwiftData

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
}
