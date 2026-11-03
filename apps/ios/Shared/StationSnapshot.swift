import Foundation

/// What a station widget last knew about its stop, kept in the App Group so a
/// failed fetch still has the day's timetable and the last live buses to fall
/// back on: the timetable is saved once a day, live buses on every fetch.
struct StationSnapshot: Codable, Equatable {
    var passes: [StationCountdown.Pass] = []
    var passesSavedAt: Date?
    /// False while the passes are only each line's next one (`stopTimetable`),
    /// not the whole day: those run out, so they're fetched on every reload.
    var passesAreWholeDay = false
    var live: [StationCountdown.Arrival] = []
    var fetchedAt: Date?

    /// The day's timetable is fetched again on a new day, once its passes have
    /// run out (past midnight it may still have been the day before's service),
    /// or when it never was the whole day.
    func needsTimetable(at date: Date, calendar: Calendar = .current) -> Bool {
        guard let passesSavedAt, passesAreWholeDay else { return true }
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
    /// bus was seen, only says how far that estimate can be trusted. Rows from
    /// before the backend sent it count as seen at the fetch.
    struct LiveRow: Decodable {
        let routeShortName: String
        let routeType: Int
        let etaMinutes: Int
        let positionAt: Double?

        func arrival(fetchedAt: Date) -> StationCountdown.Arrival {
            .init(
                line: routeShortName,
                routeType: routeType,
                arrival: fetchedAt.addingTimeInterval(Double(etaMinutes) * 60),
                seenAt: positionAt.map { min(fetchedAt, Date(epochMilliseconds: $0)) } ?? fetchedAt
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

    /// `queries:stopTimetable`: the next pass of one line+direction.
    struct NextPassRow: Decodable {
        let routeShortName: String
        let routeType: Int
        let at: Double

        var stationPass: StationCountdown.Pass {
            .init(line: routeShortName, routeType: routeType, at: Date(epochMilliseconds: at))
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

extension Date {
    init(epochMilliseconds: Double) {
        self.init(timeIntervalSince1970: epochMilliseconds / 1000)
    }
}
