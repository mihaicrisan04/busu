import Foundation

/// The station widget's rows: the next bus of each line, soonest first. Live
/// buses lie over the line's scheduled passes, and only for as long as they can
/// be trusted: minutes while fresh, an estimated clock time while aging, then
/// the timetable alone. Android keeps the same rules (`StationBoard.kt`).
enum StationCountdown {
    /// A live bus as fetched: when it should reach the station, estimated from
    /// where it was seen (`seenAt`).
    struct Arrival: Codable, Equatable {
        let line: String
        let routeType: Int
        let arrival: Date
        let seenAt: Date
    }

    /// A scheduled pass at the station.
    struct Pass: Codable, Equatable {
        let line: String
        let routeType: Int
        let at: Date
    }

    enum When: Equatable {
        /// Live and fresh: whole minutes to go.
        case minutes(Int)
        /// Live and fresh, counted down by the system between updates (Live
        /// Activities); it stops at zero, never counting back up.
        case countdown(to: Date)
        /// Live but aging: the clock time it should arrive ("~22:58").
        case estimated(Date)
        /// No trustworthy bus: the timetable's next pass.
        case scheduled(Date)

        var isLive: Bool {
            switch self {
            case .minutes, .countdown: true
            case .estimated, .scheduled: false
            }
        }
    }

    struct Row: Equatable {
        let line: String
        let routeType: Int
        let when: When
    }

    /// Minutes are shown only while the bus was seen this recently.
    static let countdownAge: TimeInterval = 2 * 60
    /// Past this, a live bus is forgotten and its line falls back on the timetable.
    static let estimateAge: TimeInterval = 10 * 60

    /// Up to `limit` lines at `date`, one row each: its soonest live bus still
    /// worth showing, otherwise its next scheduled pass.
    static func rows(live: [Arrival], scheduled: [Pass], at date: Date, limit: Int = 3) -> [Row] {
        let liveRows = live
            .filter { date.timeIntervalSince($0.seenAt) <= estimateAge && minutes(until: $0.arrival, from: date) >= 0 }
            .sorted { $0.arrival < $1.arrival }
            .map { (sortKey: $0.arrival, row: Row(line: $0.line, routeType: $0.routeType, when: when($0, at: date))) }
        let liveLines = Set(liveRows.map(\.row.line))
        let scheduledRows = scheduled
            .filter { !liveLines.contains($0.line) && minutes(until: $0.at, from: date) >= 0 }
            .sorted { $0.at < $1.at }
            .map { (sortKey: $0.at, row: Row(line: $0.line, routeType: $0.routeType, when: .scheduled($0.at))) }
        var seen = Set<String>()
        let soonestPerLine = (liveRows + scheduledRows)
            .sorted { $0.sortKey < $1.sortKey }
            .map(\.row)
            .filter { seen.insert($0.line).inserted }
        return Array(soonestPerLine.prefix(limit))
    }

    private static func when(_ arrival: Arrival, at date: Date) -> When {
        date.timeIntervalSince(arrival.seenAt) <= countdownAge
            ? .minutes(minutes(until: arrival.arrival, from: date))
            : .estimated(arrival.arrival)
    }

    /// One date per minute from `start`, so minutes turn into clock times and
    /// passes roll over without a reload.
    static func entryDates(from start: Date, count: Int = 120) -> [Date] {
        (0 ..< count).map { start.addingTimeInterval(Double($0) * 60) }
    }

    static func minutes(until arrival: Date, from date: Date) -> Int {
        Int((arrival.timeIntervalSince(date) / 60).rounded())
    }

    /// "22:58": the 24-hour clock the timetables use, whatever the phone's setting.
    static func clock(_ date: Date) -> String {
        clockFormatter.string(from: date)
    }

    private static let clockFormatter: DateFormatter = {
        let formatter = DateFormatter()
        formatter.locale = Locale(identifier: "en_US_POSIX")
        formatter.dateFormat = "HH:mm"
        return formatter
    }()
}
