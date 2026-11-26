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

    func countdown(receivedAt: Date) -> StationCountdown.Arrival {
        .init(
            line: routeShortName, routeType: routeType, etaMinutes: etaMinutes, positionAt: positionAt, fetchedAt: receivedAt
        )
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
/// with no bus it can vouch for, its next scheduled pass. Each time reads by
/// the widget's rules (`StationCountdown`). In Cluj a trip id is a
/// line+direction (`{routeId}_{directionId}`), so it's the key.
struct StationLine: Identifiable, Equatable {
    let tripId: String
    let routeShortName: String
    let routeType: Int
    let headsign: String
    /// The next live bus, nil for a scheduled row.
    let arrival: StopArrival?
    let following: StopArrival?
    let when: StationCountdown.When
    let followingWhen: StationCountdown.When?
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

    /// Live rows win while their bus can be trusted; a scheduled row only for a
    /// line+direction with no such bus and a pass still ahead. Soonest first.
    /// `receivedAt` is when the live list landed.
    static func merge(live: [StopArrival], receivedAt: Date, timetable: [StopPass], now: Date) -> [StationLine] {
        let trusted = live.compactMap { bus -> TrustedBus? in
            let arrival = bus.countdown(receivedAt: receivedAt)
            return StationCountdown.when(arrival, at: now).map { TrustedBus(bus: bus, at: arrival.arrival, when: $0) }
        }
        let buses = Dictionary(grouping: trusted.sorted { $0.at < $1.at }, by: \.bus.tripId)
        let liveLines = buses.values.compactMap { buses -> StationLine? in
            guard let next = buses.first else {
                return nil
            }
            let following = buses.dropFirst().first
            return StationLine(
                tripId: next.bus.tripId,
                routeShortName: next.bus.routeShortName,
                routeType: next.bus.routeType,
                headsign: next.bus.headsign,
                arrival: next.bus,
                following: following?.bus,
                when: next.when,
                followingWhen: following?.when,
                minutesAway: StationCountdown.minutes(until: next.at, from: now)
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
                when: .scheduled(pass.date, exact: pass.exact),
                followingWhen: nil,
                minutesAway: max(Int((seconds / 60).rounded(.up)), 0)
            )
        }
        return (liveLines + scheduledLines).sorted {
            ($0.minutesAway, $0.arrival == nil ? 1 : 0, $0.routeShortName)
                < ($1.minutesAway, $1.arrival == nil ? 1 : 0, $1.routeShortName)
        }
    }

    private struct TrustedBus {
        let bus: StopArrival
        let at: Date
        let when: StationCountdown.When
    }
}
