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

/// A Live Activity's content that can end locked behind Busu+ (BUSU-122).
protocol LockableContent: Codable, Hashable {
    /// Set on the last content when Busu+ ran out while it was live.
    var locked: Bool { get set }
}

extension LockableContent {
    /// Ended locked by the app, or gone stale after the gift with nothing
    /// bought: the backend stops updating it then, and the app may not be
    /// running to end it. A purchase that only looks lapsed may be renewing.
    func showsLocked(isStale: Bool, gate: PlusGate = .saved, at date: Date = .now) -> Bool {
        locked || (isStale && gate.isSurelyLocked(at: date))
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

    struct ContentState: LockableContent {
        let arrivesAt: UnixTime
        let atStation: Bool
        let updatedAt: UnixTime
        @FalseIfMissing var locked: Bool = false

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

    struct ContentState: LockableContent {
        struct Row: Codable, Hashable {
            let line: String
            let routeType: Int
            let arrivesAt: UnixTime
            let source: Source
            /// A scheduled row at the line's first stop: the published departure.
            @FalseIfMissing var exact: Bool = false

            /// How far the time can be trusted, by the widget's freshness rules.
            enum Source: String, Codable, Hashable {
                /// A bus seen within `Freshness.countdown`: counted down.
                case live
                /// A bus seen longer ago, up to `Freshness.estimate`: "~22:58".
                case estimated
                /// The timetable's next pass: "~22:58", or "22:58" when `exact`.
                case scheduled
            }
        }

        let rows: [Row]
        let updatedAt: UnixTime
        @FalseIfMissing var locked: Bool = false

        var staleDate: Date {
            Freshness.activityStaleDate(updatedAt: updatedAt.date)
        }

        /// The board at `date`, whenever the system draws it, each row as its
        /// source says: a bus 30 s past its time drops, a due live one reads
        /// "now", and once stale a live bus is its estimated clock time rather
        /// than a countdown nobody vouches for.
        func board(at date: Date, isStale: Bool) -> [StationCountdown.Row] {
            rows.compactMap { row in
                let arrival = row.arrivesAt.date
                let minutes = StationCountdown.minutes(until: arrival, from: date)
                guard minutes >= 0 else { return nil }
                let when: StationCountdown.When = switch row.source {
                case .scheduled: .scheduled(arrival, exact: row.exact)
                case .estimated: .estimated(arrival)
                case .live where minutes == 0: .minutes(0)
                case .live where isStale: .estimated(arrival)
                case .live: .countdown(to: arrival)
                }
                return .init(line: row.line, routeType: row.routeType, when: when)
            }
        }
    }
}
