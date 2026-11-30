import Foundation

/// What the live map can honestly say about its buses right now.
enum LiveStatus: String, Equatable {
    /// Waiting for the first vehicles.
    case loading
    /// Buses on the map, or nothing worth saying.
    case running
    /// Outside service hours and no bus is out.
    case asleep
    /// The backend has been unreachable past the reconnect grace.
    case offline

    /// How long an in-hours empty map keeps saying "loading" after the first
    /// tick (the backend arms its vehicle sync on our heartbeat).
    static let loadingGrace: TimeInterval = 60

    static func resolve(
        isOffline: Bool,
        hasVehicles: Bool,
        firstTickAt: Date?,
        now: Date = .now
    ) -> LiveStatus {
        if isOffline {
            return .offline
        }
        if hasVehicles {
            return .running
        }
        guard let firstTickAt else { return .loading }
        if !isServiceHours(now) {
            return .asleep
        }
        return now.timeIntervalSince(firstTickAt) < loadingGrace ? .loading : .running
    }

    /// Mirrors the backend's `inServiceHours` (convex/tranzy/vehicles.ts):
    /// 03:00–20:00 UTC sits inside Cluj service hours in summer and winter time.
    static func isServiceHours(_ date: Date) -> Bool {
        var utc = Calendar(identifier: .gregorian)
        utc.timeZone = .gmt
        return (3 ..< 20).contains(utc.component(.hour, from: date))
    }

    /// The service morning the next first bus belongs to: today before noon,
    /// otherwise tomorrow.
    static func nextServiceMorning(after now: Date, calendar: Calendar = CityClock.calendar) -> Date {
        calendar.component(.hour, from: now) < 12
            ? now
            : calendar.date(byAdding: .day, value: 1, to: calendar.startOfDay(for: now)) ?? now
    }

    /// The earliest departure across every line on the timetables of the
    /// service day starting on `morning`, still ahead of `now` when that day
    /// is already running.
    static func firstDeparture(
        in rows: [PlainSchedule],
        morning: Date,
        now: Date,
        calendar: Calendar = CityClock.calendar
    ) -> Departure? {
        let clock = ServiceClock(now, calendar: calendar)
        let floor = calendar.isDate(clock.start, inSameDayAs: morning) ? clock.minute : 0
        return rows
            .flatMap { $0.inDepartures.departures + $0.outDepartures.departures }
            .filter { $0.serviceMinute >= floor }
            .min { $0.serviceMinute < $1.serviceMinute }
    }
}
