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
