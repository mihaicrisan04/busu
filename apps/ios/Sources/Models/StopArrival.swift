import SwiftUI

/// One bus approaching a stop, from `queries:stopArrivals` — the list is already
/// sorted by ETA server-side. ETA is a distance-based estimate (the Cluj GTFS has
/// no scheduled stop times), so surface it as such.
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

    var id: String {
        vehicleId
    }

    var color: Color {
        Color.forLine(routeType: routeType, shortName: routeShortName)
    }
}

/// The next scheduled pass of one line+direction at a stop, from
/// `actions:getStopTimetable`: the terminal departure plus the estimated travel
/// time, so as rough as `StopArrival`, except at the line's first stop, where
/// it's the published departure itself (`exact`). `time` is on the city's clock.
struct StopPass: Decodable, Equatable {
    let routeId: Int
    let routeShortName: String
    let routeType: Int
    let routeColor: String?
    let tripId: String
    let directionId: Int
    let headsign: String
    let time: String
    /// Epoch milliseconds.
    let at: Double
    @FalseIfMissing var exact: Bool = false

    var date: Date {
        Date(epochMilliseconds: at)
    }
}

/// One line+direction at a station: its next live bus and the one after, or,
/// with no bus out, its next scheduled pass. In Cluj a trip id is a
/// line+direction (`{routeId}_{directionId}`), so it's the key.
struct StationLine: Identifiable, Equatable {
    let tripId: String
    let routeShortName: String
    let routeType: Int
    let headsign: String
    /// The next live bus, nil for a scheduled row.
    let arrival: StopArrival?
    let following: StopArrival?
    let scheduled: StopPass?
    let minutesAway: Int

    var id: String {
        tripId
    }

    var color: Color {
        Color.forLine(routeType: routeType, shortName: routeShortName)
    }

    /// Live rows win; a scheduled row only for a line+direction with no live bus
    /// and a pass still ahead. Soonest first.
    static func merge(live: [StopArrival], timetable: [StopPass], now: Date) -> [StationLine] {
        let buses = Dictionary(grouping: live.sorted { $0.etaMinutes < $1.etaMinutes }, by: \.tripId)
        let liveLines = buses.values.compactMap { buses -> StationLine? in
            guard let next = buses.first else {
                return nil
            }
            return StationLine(
                tripId: next.tripId,
                routeShortName: next.routeShortName,
                routeType: next.routeType,
                headsign: next.headsign,
                arrival: next,
                following: buses.dropFirst().first,
                scheduled: nil,
                minutesAway: next.etaMinutes
            )
        }
        let scheduledLines = timetable.compactMap { pass -> StationLine? in
            let seconds = pass.date.timeIntervalSince(now)
            guard buses[pass.tripId] == nil, seconds > -60 else {
                return nil
            }
            return StationLine(
                tripId: pass.tripId,
                routeShortName: pass.routeShortName,
                routeType: pass.routeType,
                headsign: pass.headsign,
                arrival: nil,
                following: nil,
                scheduled: pass,
                minutesAway: max(Int((seconds / 60).rounded(.up)), 0)
            )
        }
        return (liveLines + scheduledLines).sorted {
            ($0.minutesAway, $0.arrival == nil ? 1 : 0, $0.routeShortName)
                < ($1.minutesAway, $1.arrival == nil ? 1 : 0, $1.routeShortName)
        }
    }
}
