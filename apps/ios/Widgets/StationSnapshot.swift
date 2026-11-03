import Foundation

/// What a station widget last knew about its stop, kept in the App Group so a
/// failed fetch still has the day's timetable and the last live buses to fall
/// back on: the timetable is saved once a day, live buses on every fetch.
struct StationSnapshot: Codable, Equatable {
    var passes: [StationCountdown.Pass] = []
    var passesSavedAt: Date?
    var live: [StationCountdown.Arrival] = []
    var fetchedAt: Date?

    /// The day's timetable is fetched again on a new day, or once its passes
    /// have run out (past midnight it may still have been the day before's service).
    func needsTimetable(at date: Date, calendar: Calendar = .current) -> Bool {
        guard let passesSavedAt else { return true }
        return !calendar.isDate(passesSavedAt, inSameDayAs: date) || !passes.contains { $0.at > date }
    }

    func rows(at date: Date) -> [StationCountdown.Row] {
        StationCountdown.rows(live: live, scheduled: passes, at: date)
    }
}

/// The backend's rows, as the widget fetches them.
enum StationFeed {
    /// `queries:stopArrivals`. `etaMinutes` already counts from when the backend
    /// answered, so the arrival is anchored on the fetch; `positionAt`, when the
    /// bus was seen, only says how far that estimate can be trusted.
    struct LiveRow: Decodable {
        let routeShortName: String
        let routeType: Int
        let etaMinutes: Int
        let positionAt: Double

        func arrival(fetchedAt: Date) -> StationCountdown.Arrival {
            .init(
                line: routeShortName,
                routeType: routeType,
                arrival: fetchedAt.addingTimeInterval(Double(etaMinutes) * 60),
                seenAt: min(fetchedAt, Date(epochMilliseconds: positionAt))
            )
        }
    }

    /// `queries:stopDayTimetable`: every pass of one line+direction today.
    struct DayRow: Decodable {
        let routeShortName: String
        let routeType: Int
        let passes: [Double]

        var stationPasses: [StationCountdown.Pass] {
            passes.map { .init(line: routeShortName, routeType: routeType, at: Date(epochMilliseconds: $0)) }
        }
    }
}

/// One snapshot file per station in the App Group container.
enum StationSnapshotStore {
    private static func fileURL(stopId: Int) -> URL? {
        FileManager.default
            .containerURL(forSecurityApplicationGroupIdentifier: WidgetTimetableStore.appGroup)?
            .appendingPathComponent("station-\(stopId).json")
    }

    static func load(stopId: Int) -> StationSnapshot {
        guard let url = fileURL(stopId: stopId), let data = try? Data(contentsOf: url) else { return StationSnapshot() }
        return (try? JSONDecoder().decode(StationSnapshot.self, from: data)) ?? StationSnapshot()
    }

    static func save(_ snapshot: StationSnapshot, stopId: Int) {
        guard let url = fileURL(stopId: stopId), let data = try? JSONEncoder().encode(snapshot) else { return }
        try? data.write(to: url, options: .atomic)
    }
}
