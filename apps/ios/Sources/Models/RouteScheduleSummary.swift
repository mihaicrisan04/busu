import Foundation

/// One direction of a line's timetable for today: where you board, where it's
/// headed, and that terminal's departure list.
struct DirectionSchedule: Identifiable {
    let boardStop: String
    let destination: String
    let departures: [Departure]

    var id: String {
        "\(boardStop)→\(destination)"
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
                boardStop: row.inStopName, destination: row.outStopName, departures: inDeps
            ))
        }
        if !outDeps.isEmpty {
            dirs.append(DirectionSchedule(
                boardStop: row.outStopName, destination: row.inStopName, departures: outDeps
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
}

extension PlainSchedule {
    /// Departures for a direction. Direction→terminal column is a heuristic
    /// (0→in, 1→out); falls back to the non-empty column.
    func departures(directionId: Int) -> [Departure] {
        let outbound = directionId == 1
        let primary = outbound ? outDepartures : inDepartures
        let fallback = outbound ? inDepartures : outDepartures
        return (primary.isEmpty ? fallback : primary).departures
    }
}
