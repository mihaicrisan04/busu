import ActivityKit
import Foundation

/// One bus followed to one station: the Live Activity the app starts and the
/// widget extension draws. The backend pushes the same `ContentState` JSON.
struct FollowAttributes: ActivityAttributes {
    let line: String
    let routeType: Int
    let tone: BrandTone
    let headsign: String
    let stopId: Int
    let stopName: String
    let vehicleId: String
    let startedAt: Date

    /// Times are unix seconds, as the backend's pushes carry them.
    struct ContentState: Codable, Hashable {
        /// When the bus is expected at the station.
        let arrivesAt: Double
        let atStation: Bool
        let updatedAt: Double

        var arrival: Date {
            Date(timeIntervalSince1970: arrivesAt)
        }

        /// Whole minutes left, rounded like the app's arrival list.
        func minutes(at date: Date) -> Int {
            StationCountdown.minutes(until: arrival, from: date)
        }

        /// The moment the minutes reach zero, after which the bus reads "now".
        var dueDate: Date {
            arrival.addingTimeInterval(-30)
        }

        /// Stale once due, so the countdown never runs back up, or once no
        /// update came for a while, so an old estimate doesn't pass as live.
        var staleDate: Date? {
            atStation ? nil : min(dueDate, LiveActivityStaleness.staleDate(updatedAt: updatedAt))
        }
    }
}

/// A station watched on the lock screen: its next three lines. The backend
/// pushes the same `ContentState` JSON.
struct StationWatchAttributes: ActivityAttributes {
    let stopId: Int
    let stopName: String
    let tone: BrandTone
    let startedAt: Date

    struct ContentState: Codable, Hashable {
        struct Row: Codable, Hashable {
            let line: String
            let routeType: Int
            /// Unix seconds.
            let arrivesAt: Double
            /// A live bus; false for the timetable's next pass.
            let live: Bool

            var arrival: Date {
                Date(timeIntervalSince1970: arrivesAt)
            }
        }

        let rows: [Row]
        /// Unix seconds.
        let updatedAt: Double

        var staleDate: Date {
            LiveActivityStaleness.staleDate(updatedAt: updatedAt)
        }
    }
}

enum LiveActivityStaleness {
    /// Without an update for this long, an activity shows clock times and when
    /// it was last updated instead of a countdown. The backend uses the same.
    static let after: TimeInterval = 3 * 60

    static func staleDate(updatedAt: Double) -> Date {
        Date(timeIntervalSince1970: updatedAt + after)
    }
}
