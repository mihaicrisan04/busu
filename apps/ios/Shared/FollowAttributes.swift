import ActivityKit
import Foundation

/// A time as the backend's Live Activity pushes carry it: unix seconds.
struct UnixTime: Codable, Hashable {
    let date: Date

    init(_ date: Date) {
        self.date = date
    }

    init(from decoder: Decoder) throws {
        date = try Date(timeIntervalSince1970: decoder.singleValueContainer().decode(Double.self))
    }

    func encode(to encoder: Encoder) throws {
        var container = encoder.singleValueContainer()
        try container.encode(date.timeIntervalSince1970)
    }
}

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

    struct ContentState: Codable, Hashable {
        let arrivesAt: UnixTime
        let atStation: Bool
        let updatedAt: UnixTime

        /// Whole minutes left, rounded like the app's arrival list.
        func minutes(at date: Date) -> Int {
            StationCountdown.minutes(until: arrivesAt.date, from: date)
        }

        /// The moment the minutes reach zero, after which the bus reads "now".
        var dueDate: Date {
            arrivesAt.date.addingTimeInterval(-30)
        }

        /// Stale once due, so it reads "now", or once no update came for a
        /// while, so an old estimate doesn't pass as live.
        var staleDate: Date? {
            atStation ? nil : min(dueDate, Freshness.activityStaleDate(updatedAt: updatedAt.date))
        }

        /// "now" once due, the estimated clock time once stale, a countdown otherwise.
        func when(at date: Date, isStale: Bool) -> StationCountdown.When {
            if atStation || dueDate <= date {
                .minutes(0)
            } else if isStale {
                .estimated(arrivesAt.date)
            } else {
                .countdown(to: arrivesAt.date)
            }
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
            let arrivesAt: UnixTime
            /// A live bus; false for the timetable's next pass.
            let live: Bool
        }

        let rows: [Row]
        let updatedAt: UnixTime

        var staleDate: Date {
            Freshness.activityStaleDate(updatedAt: updatedAt.date)
        }

        /// The board at `date`, whenever the system draws it: a bus 30 s past
        /// its time drops, a due one reads "now", and once stale a live bus is
        /// its estimated clock time rather than a countdown nobody vouches for.
        func board(at date: Date, isStale: Bool) -> [StationCountdown.Row] {
            rows.compactMap { row in
                let arrival = row.arrivesAt.date
                let minutes = StationCountdown.minutes(until: arrival, from: date)
                guard minutes >= 0 else { return nil }
                let when: StationCountdown.When = if !row.live {
                    .scheduled(arrival)
                } else if minutes == 0 {
                    .minutes(0)
                } else if isStale {
                    .estimated(arrival)
                } else {
                    .countdown(to: arrival)
                }
                return .init(line: row.line, routeType: row.routeType, when: when)
            }
        }
    }
}
