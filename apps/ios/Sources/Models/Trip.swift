import Combine
import ConvexMobile
import Foundation

struct Trip: Decodable, Identifiable, Equatable {
    let _id: String
    @ConvexInt var routeId: Int
    let tripId: String
    let tripHeadsign: String
    @ConvexInt var directionId: Int
    @OptionalConvexInt var blockId: Int?
    let shapeId: String
    @OptionalConvexInt var wheelchairAccessible: Int?
    @OptionalConvexInt var bikesAllowed: Int?

    var id: String {
        _id
    }
}
