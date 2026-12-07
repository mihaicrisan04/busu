import SwiftUI

/// One bus approaching a stop, from `queries:stopArrivals` — the list is already
/// sorted by ETA server-side. ETA is an estimate (the Cluj GTFS has no
/// scheduled stop times) that counts from when the backend answered, and
/// `positionAt` (epoch milliseconds) is when the bus was seen.
struct StopArrival: Decodable, Identifiable, Equatable {
    let vehicleId: String
    let label: String?
    let routeId: Int
    let routeShortName: String
    let routeType: Int
    let routeColor: String?
    let tripId: String
    let headsign: String
    let etaMinutes: Int
    let stopsAway: Int
    let positionAt: Double

    var id: String {
        vehicleId
    }

    var color: Color {
        Color.forLine(routeType: routeType, shortName: routeShortName)
    }

    /// The same mapping the widget's rows go through.
    func countdown(receivedAt: Date) -> StationCountdown.Arrival {
        StationFeed.LiveRow(
            routeShortName: routeShortName,
            routeType: routeType,
            etaMinutes: etaMinutes,
            positionAt: positionAt,
            headsign: headsign
        )
        .arrival(fetchedAt: receivedAt)
    }
}

/// A scheduled pass of one line+direction at a stop: the terminal departure
/// plus the estimated travel time, so as rough as `StopArrival`, except at the
/// line's first stop, where it's the published departure itself (`exact`).
/// `actions:getStopTimetable` answers the next one per line+direction, with
/// the ids; `day(_:next:)` fills in the rest of the day from
/// `queries:stopDayTimetable`.
struct StopPass: Decodable, Equatable {
    let routeId: Int
    let routeShortName: String
    let routeType: Int
    let tripId: String
    let directionId: Int
    let headsign: String
    /// Epoch milliseconds.
    let at: Double
    @FalseIfMissing var exact: Bool = false

    var date: Date {
        Date(epochMilliseconds: at)
    }

    /// Every pass today of the line+directions in `next`, which carry the ids
    /// the day's rows lack. One the day's timetable doesn't have keeps its
    /// next pass alone.
    static func day(_ day: [StationFeed.DayRow], next: [StopPass]) -> [StopPass] {
        next.flatMap { pass in
            guard let row = day.first(where: {
                $0.routeShortName == pass.routeShortName && $0.directionId == pass.directionId
            }) else {
                return [pass]
            }
            return row.passes.map {
                StopPass(
                    routeId: pass.routeId,
                    routeShortName: pass.routeShortName,
                    routeType: pass.routeType,
                    tripId: pass.tripId,
                    directionId: pass.directionId,
                    headsign: pass.headsign,
                    at: $0,
                    exact: row.exact
                )
            }
        }
    }
}

/// One line+direction at a station: its next live bus, or, with no bus it can
/// vouch for, its next scheduled pass, then the two buses after it as clock
/// times. Each time reads by the widget's rules (`StationCountdown`). In Cluj a
/// trip id is a line+direction (`{routeId}_{directionId}`), so it's the key.
struct StationLine: Identifiable, Equatable {
    let tripId: String
    let routeId: Int
    let routeShortName: String
    let routeType: Int
    let headsign: String
    /// The next live bus, nil for a scheduled row.
    let arrival: StopArrival?
    let when: StationCountdown.When
    /// Up to two buses after the next one: further live buses, then passes.
    let later: [StationCountdown.Later]
    let minutesAway: Int

    var id: String {
        tripId
    }

    var color: Color {
        Color.forLine(routeType: routeType, shortName: routeShortName)
    }

    /// How often a station's rows read their times again, so a bus ages from
    /// minutes into "~22:58" without waiting for new data.
    static let clock = PeriodicTimelineSchedule(from: .now, by: 10)

    /// The station's lines at `now` by the widget's rule
    /// (`StationCountdown.lines`), one per trip, starred route ids first.
    /// `receivedAt` is when the live list landed.
    static func merge(
        live: [StopArrival],
        receivedAt: Date,
        timetable: [StopPass],
        now: Date,
        starred: Set<Int> = []
    ) -> [StationLine] {
        StationCountdown.lines(
            live: live.map { .init(key: Trip(id: $0.tripId, routeId: $0.routeId), value: $0) },
            scheduled: timetable.map { .init(key: Trip(id: $0.tripId, routeId: $0.routeId), value: $0.pass) },
            at: now,
            order: .starredFirst { starred.contains($0.routeId) },
            arrival: { $0.countdown(receivedAt: receivedAt) }
        )
        .map { line in
            StationLine(
                tripId: line.key.id,
                routeId: line.key.routeId,
                routeShortName: line.line,
                routeType: line.routeType,
                headsign: line.headsign ?? "",
                arrival: line.bus,
                when: line.when,
                later: line.later,
                minutesAway: max(StationCountdown.minutes(until: line.at, from: now), 0)
            )
        }
    }

    /// Where a station's lines go, most served first: their distinct
    /// destinations as the feed writes them, less a leading "Disp.", at most
    /// three ("Clăbucet", "VIVO").
    static func destinations(_ lines: [StationLine]) -> [String] {
        let names = lines.map { line in
            line.headsign.hasPrefix("Disp.")
                ? line.headsign.dropFirst("Disp.".count).trimmingCharacters(in: .whitespaces)
                : line.headsign
        }
        let counts = Dictionary(names.map { ($0, 1) }, uniquingKeysWith: +)
        var seen = Set<String>()
        let distinct = names.filter { seen.insert($0).inserted }
        return Array(
            distinct.enumerated()
                .sorted { (-counts[$0.element, default: 0], $0.offset) < (-counts[$1.element, default: 0], $1.offset) }
                .map(\.element)
                .prefix(3)
        )
    }

    /// "to Clăbucet, Bucium, VIVO", on a station's search row; nil with no lines.
    static func destinationsText(_ destinations: [String]) -> String? {
        destinations.isEmpty ? nil : String(localized: "to \(destinations.joined(separator: ", "))")
    }

    /// A trip's id and its route's: the line's key, and what starring matches.
    private struct Trip: Hashable {
        let id: String
        let routeId: Int
    }
}

private extension StopPass {
    var pass: StationCountdown.Pass {
        .init(line: routeShortName, routeType: routeType, at: date, exact: exact, headsign: headsign)
    }
}
