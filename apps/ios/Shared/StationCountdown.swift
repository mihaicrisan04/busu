import Foundation

/// The station widget's rows: the next bus of each line, soonest first, counted
/// down from one fetch.
enum StationCountdown {
    struct Arrival: Equatable {
        let line: String
        let routeType: Int
        let arrival: Date
    }

    struct Row: Equatable {
        let line: String
        let routeType: Int
        let minutes: Int
    }

    /// Up to `limit` lines at `date`. A bus drops off once its rounded minutes
    /// go below zero, and the line's next bus takes its place.
    static func rows(_ arrivals: [Arrival], at date: Date, limit: Int = 3) -> [Row] {
        var seen = Set<String>()
        let next = arrivals
            .map { Row(line: $0.line, routeType: $0.routeType, minutes: minutes(until: $0.arrival, from: date)) }
            .filter { $0.minutes >= 0 }
            .sorted { $0.minutes < $1.minutes }
            .filter { seen.insert($0.line).inserted }
        return Array(next.prefix(limit))
    }

    /// One date per minute from `start` while any bus is still on the board.
    static func entryDates(_ arrivals: [Arrival], from start: Date, limit: Int = 60) -> [Date] {
        guard let last = arrivals.map(\.arrival).max() else { return [start] }
        return (0 ..< limit)
            .map { start.addingTimeInterval(Double($0) * 60) }
            .filter { $0 <= last.addingTimeInterval(90) }
    }

    static func minutes(until arrival: Date, from date: Date) -> Int {
        Int((arrival.timeIntervalSince(date) / 60).rounded())
    }
}
