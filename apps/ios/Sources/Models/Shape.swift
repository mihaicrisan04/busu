import Combine
import ConvexMobile
import CoreLocation
import Foundation

struct ShapePoint: Decodable, Identifiable {
    let _id: String
    let shapeId: String
    @ConvexFloat var shapePtLat: Double
    @ConvexFloat var shapePtLon: Double
    @ConvexInt var shapePtSequence: Int
    @OptionalConvexFloat var shapeDistTraveled: Double?

    var id: String {
        _id
    }

    var coordinate: CLLocationCoordinate2D {
        CLLocationCoordinate2D(latitude: shapePtLat, longitude: shapePtLon)
    }
}
