import Foundation

/// Mirrors queries:liveFleet: the rows of queries:liveVehicles, sent as one
/// array per field so the answer is about a quarter of the size.
struct LiveFleet: Decodable {
    let vehicles: [Vehicle]

    private struct Answer: Decodable {
        struct Routes: Decodable {
            let ids: [Int]
            let shortNames: [String]
            let colors: [String?]
            let types: [Int]
        }

        struct Vehicles: Decodable {
            let ids: [String]
            let labels: [String?]
            let latitudes: [Double]
            let longitudes: [Double]
            let secondsBeforeNewest: [Double]
            let routes: [Int]
            let tripIds: [String?]
        }

        let routes: Routes
        /// Epoch milliseconds.
        let newestFix: Double
        let vehicles: Vehicles

        var linesUp: Bool {
            [routes.shortNames.count, routes.colors.count, routes.types.count].allSatisfy { $0 == routes.ids.count }
                && [
                    vehicles.labels.count, vehicles.latitudes.count, vehicles.longitudes.count,
                    vehicles.secondsBeforeNewest.count, vehicles.routes.count, vehicles.tripIds.count
                ].allSatisfy { $0 == vehicles.ids.count }
                && vehicles.routes.allSatisfy(routes.ids.indices.contains)
        }
    }

    init(from decoder: Decoder) throws {
        let answer = try Answer(from: decoder)
        guard answer.linesUp else {
            throw DecodingError.dataCorrupted(.init(codingPath: decoder.codingPath, debugDescription: "columns don't line up"))
        }
        let (routes, rows) = (answer.routes, answer.vehicles)
        vehicles = rows.ids.indices.map { index in
            let route = rows.routes[index]
            let fixedAt = (answer.newestFix - rows.secondsBeforeNewest[index] * 1000).rounded()
            return Vehicle(
                _id: rows.ids[index],
                label: rows.labels[index],
                latitude: rows.latitudes[index],
                longitude: rows.longitudes[index],
                timestamp: Self.timestamp(milliseconds: fixedAt),
                routeId: routes.ids[route],
                tripId: rows.tripIds[index],
                routeShortName: routes.shortNames[route],
                routeColor: routes.colors[route],
                routeType: routes.types[route]
            )
        }
    }

    /// The format cuts off what's past the millisecond, and a Date can hold one
    /// a hair short: the extra tenth keeps it from reading one lower.
    private static func timestamp(milliseconds: Double) -> String {
        Date(timeIntervalSince1970: (milliseconds + 0.1) / 1000).formatted(timestampFormat)
    }

    private static let timestampFormat = Date.ISO8601FormatStyle(includingFractionalSeconds: true)
}
