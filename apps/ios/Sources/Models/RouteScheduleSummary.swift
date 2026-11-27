import Foundation

/// One direction of a line's timetable for today: where you board, where it's
/// headed, and that terminal's departure list.
struct DirectionSchedule: Identifiable {
    let directionId: Int
    let boardStop: String
    let destination: String
    let departures: [Departure]

    var id: Int {
        directionId
    }

    /// Next departure at/after `nowMinutes` (minutes since local midnight).
    func next(after nowMinutes: Int) -> Departure? {
        departures.first { $0.minutesOfDay >= nowMinutes }
    }
}

/// Today's next-departure summary for a line — both directions. Built from the
/// scraped `PlainSchedule` row for the current service day. A direction is
/// included only if it has at least one departure today.
struct RouteScheduleSummary {
    let directions: [DirectionSchedule]

    init(_ row: PlainSchedule) {
        var dirs: [DirectionSchedule] = []
        let inDeps = row.inDepartures.departures
        let outDeps = row.outDepartures.departures
        if !inDeps.isEmpty {
            dirs.append(DirectionSchedule(
                directionId: 0, boardStop: row.inStopName, destination: row.outStopName, departures: inDeps
            ))
        }
        if !outDeps.isEmpty {
            dirs.append(DirectionSchedule(
                directionId: 1, boardStop: row.outStopName, destination: row.inStopName, departures: outDeps
            ))
        }
        directions = dirs
    }
}

extension Date {
    /// Minutes since local midnight — matches `Departure.minutesOfDay`.
    var minutesOfDay: Int {
        let c = Calendar.current.dateComponents([.hour, .minute], from: self)
        return (c.hour ?? 0) * 60 + (c.minute ?? 0)
    }

    private static let iso8601 = ISO8601DateFormatter()

    /// Parse a Tranzy timestamp (e.g. "2026-06-14T15:30:07.000Z"); fractional
    /// seconds tolerated.
    static func fromISO8601(_ string: String) -> Date? {
        iso8601.formatOptions = [.withInternetDateTime, .withFractionalSeconds]
        if let date = iso8601.date(from: string) {
            return date
        }
        iso8601.formatOptions = [.withInternetDateTime]
        return iso8601.date(from: string)
    }
}

extension PlainSchedule {
    /// Departures for a direction: the backend orients timetables so 0 is
    /// `in` and 1 is `out`. By default falls back to the non-empty column.
    func departures(directionId: Int, fallingBack: Bool = true) -> [Departure] {
        let outbound = directionId == 1
        let primary = outbound ? outDepartures : inDepartures
        let fallback = outbound ? inDepartures : outDepartures
        return (primary.isEmpty && fallingBack ? fallback : primary).departures
    }
}
