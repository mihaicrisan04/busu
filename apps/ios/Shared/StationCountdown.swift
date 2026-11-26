import Foundation

/// When a station's buses come, on the widget, the Live Activities and the
/// app's station screens alike. Live buses lie over the line's scheduled
/// passes, and only for as long as they can be trusted: minutes while fresh, an
/// estimated clock time while aging, then the timetable alone. Android keeps
/// the same rules (`StationBoard.kt`).
enum StationCountdown {
    /// A live bus as fetched: when it should reach the station, estimated from
    /// where it was seen (`seenAt`).
    struct Arrival: Codable, Equatable {
        let line: String
        let routeType: Int
        let arrival: Date
        let seenAt: Date
    }

    /// A scheduled pass at the station: the line's published departure when
    /// the station is its first stop (`exact`), otherwise that departure plus
    /// an estimated ride, so only roughly when the bus comes.
    struct Pass: Codable, Equatable {
        let line: String
        let routeType: Int
        let at: Date
        @FalseIfMissing var exact: Bool = false
    }

    enum When: Equatable {
        /// Live and fresh: whole minutes to go.
        case minutes(Int)
        /// Live and fresh, counted down by the system between updates (Live
        /// Activities); it stops at zero, never counting back up.
        case countdown(to: Date)
        /// Live but aging: the clock time it should arrive ("~22:58").
        case estimated(Date)
        /// No trustworthy bus: the timetable's next pass, "22:58" when it's the
        /// published departure, "~22:58" when the ride to here is estimated.
        case scheduled(Date, exact: Bool)

        var isLive: Bool {
            switch self {
            case .minutes, .countdown: true
            case .estimated, .scheduled: false
            }
        }

        /// Shown with a "~" and read as "about".
        var isApproximate: Bool {
            switch self {
            case .minutes, .countdown: false
            case .estimated: true
            case let .scheduled(_, exact): !exact
            }
        }
    }

    struct Row: Equatable {
        let line: String
        let routeType: Int
        let when: When
    }

    /// Up to `limit` lines at `date`, one row each: its soonest live bus still
    /// worth showing, otherwise its next scheduled pass. A fresh bus is whole
    /// minutes, or a `countdown` for a Live Activity, which the system runs.
    static func rows(
        live: [Arrival], scheduled: [Pass], at date: Date, limit: Int = 3, countsDown: Bool = false
    ) -> [Row] {
        let liveRows = live
            .sorted { $0.arrival < $1.arrival }
            .compactMap { arrival in
                when(arrival, at: date, countsDown: countsDown).map {
                    (sortKey: arrival.arrival, row: Row(line: arrival.line, routeType: arrival.routeType, when: $0))
                }
            }
        let liveLines = Set(liveRows.map(\.row.line))
        let scheduledRows = scheduled
            .filter { !liveLines.contains($0.line) && minutes(until: $0.at, from: date) >= 0 }
            .sorted { $0.at < $1.at }
            .map { (sortKey: $0.at, row: Row(line: $0.line, routeType: $0.routeType, when: .scheduled($0.at, exact: $0.exact))) }
        var seen = Set<String>()
        let soonestPerLine = (liveRows + scheduledRows)
            .sorted { $0.sortKey < $1.sortKey }
            .map(\.row)
            .filter { seen.insert($0.line).inserted }
        return Array(soonestPerLine.prefix(limit))
    }

    /// What a live bus shows at `date`, nil once it's too old to trust or its
    /// time has gone by, when its line falls back on the timetable.
    static func when(_ arrival: Arrival, at date: Date, countsDown: Bool = false) -> When? {
        let age = date.timeIntervalSince(arrival.seenAt)
        return if age > Freshness.estimate || minutes(until: arrival.arrival, from: date) < 0 {
            nil
        } else if age > Freshness.countdown {
            .estimated(arrival.arrival)
        } else if countsDown {
            .countdown(to: arrival.arrival)
        } else {
            .minutes(minutes(until: arrival.arrival, from: date))
        }
    }

    /// One date per minute from `start`, so minutes turn into clock times and
    /// passes roll over without a reload.
    static func entryDates(from start: Date, count: Int = 120) -> [Date] {
        (0 ..< count).map { start.addingTimeInterval(Double($0) * 60) }
    }

    static func minutes(until arrival: Date, from date: Date) -> Int {
        Int((arrival.timeIntervalSince(date) / 60).rounded())
    }
}

extension StationCountdown.Arrival {
    /// A bus as the backend answered at `fetchedAt`: `etaMinutes` already
    /// counts from that answer, so the arrival is anchored on it; `positionAt`
    /// (epoch milliseconds), when the bus was seen, only says how far that
    /// estimate can be trusted.
    init(line: String, routeType: Int, etaMinutes: Int, positionAt: Double, fetchedAt: Date) {
        self.init(
            line: line,
            routeType: routeType,
            arrival: fetchedAt.addingTimeInterval(Double(etaMinutes) * 60),
            seenAt: min(fetchedAt, Date(epochMilliseconds: positionAt))
        )
    }
}
