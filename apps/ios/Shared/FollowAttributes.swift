import ActivityKit
import Foundation

/// One bus followed to one station: the Live Activity the app starts and the
/// widget extension draws.
struct FollowAttributes: ActivityAttributes {
    let line: String
    let routeType: Int
    let tone: BrandTone
    let headsign: String
    let stopId: Int
    let stopName: String
    let vehicleId: String
    let startedAt: Date

    struct ContentState: Codable, Hashable {
        /// When the bus is expected at the station.
        let arrival: Date
        let atStation: Bool

        /// Whole minutes left, rounded like the app's arrival list.
        func minutes(at date: Date) -> Int {
            StationCountdown.minutes(until: arrival, from: date)
        }

        /// The moment the minutes reach zero, after which the bus reads "now"
        /// without the app having to say so.
        var dueDate: Date {
            arrival.addingTimeInterval(-30)
        }
    }
}
