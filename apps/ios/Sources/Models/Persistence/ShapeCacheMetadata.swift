import Foundation
import SwiftData

@Model
final class ShapeCacheMetadata {
    @Attribute(.unique) var shapeId: String
    var downloadedAt: Date
    var pointCount: Int

    init(shapeId: String, downloadedAt: Date = Date(), pointCount: Int) {
        self.shapeId = shapeId
        self.downloadedAt = downloadedAt
        self.pointCount = pointCount
    }
}
