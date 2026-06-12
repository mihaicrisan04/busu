import CoreLocation
import Foundation
import SwiftData

@Model
final class LocalShape {
    var shapeId: String
    var sequence: Int
    var latitude: Double
    var longitude: Double
    var distTraveled: Double?

    init(
        shapeId: String,
        sequence: Int,
        latitude: Double,
        longitude: Double,
        distTraveled: Double? = nil
    ) {
        self.shapeId = shapeId
        self.sequence = sequence
        self.latitude = latitude
        self.longitude = longitude
        self.distTraveled = distTraveled
    }

    var coordinate: CLLocationCoordinate2D {
        CLLocationCoordinate2D(latitude: latitude, longitude: longitude)
    }
}
