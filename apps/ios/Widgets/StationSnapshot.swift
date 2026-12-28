import Foundation

/// What a station widget last knew about its stop, kept in the App Group so a
/// failed fetch still has the day's timetable and the last live buses to fall
/// back on: the timetable is saved once a day, live buses on every fetch.
struct StationSnapshot: Codable, Equatable {
    var passes: [StationCountdown.Pass] = []
    var passesSavedAt: Date?
    var live: [StationCountdown.Arrival] = []
    var fetchedAt: Date?
    /// For when iOS has cleared the station list; nil in older snapshots.
    var stationName: String?
    /// When a reload last asked for the next one after `wokenReload`.
    var wokenReloadAt: Date?

    static let reload: TimeInterval = 5 * 60
    /// On a slow connection, waking an idle backend leaves no time to wait for
    /// its buses. By now it's awake, so the next reload gets them right away.
    static let wokenReload: TimeInterval = 60

    /// The day's timetable is fetched again on a new day, once its passes
    /// have run out (past midnight it may still have been the day before's
    /// service), or when it was saved before passes named their destination.
    func needsTimetable(at date: Date, calendar: Calendar = .current) -> Bool {
        guard let passesSavedAt else { return true }
        return !calendar.isDate(passesSavedAt, inSameDayAs: date)
            || !passes.contains { $0.at > date }
            || passes.contains { $0.headsign == nil }
    }

    /// How long until the next reload. While the bus feed is down the backend
    /// looks idle every time, so the short wait is never used twice in a row,
    /// also by two widgets on the same station, which share this snapshot.
    mutating func nextReload(isOnlyWoken: Bool, at date: Date) -> TimeInterval {
        let sinceWoken = wokenReloadAt.map { date.timeIntervalSince($0) }
        guard isOnlyWoken, sinceWoken.map({ !(0 ..< Self.reload).contains($0) }) ?? true else { return Self.reload }
        wokenReloadAt = date
        return Self.wokenReload
    }

    /// As many rows as the large widget shows; the medium one takes the first three.
    static let rowLimit = 7

    func rows(at date: Date, starred: Set<String>) -> [StationCountdown.Row] {
        StationCountdown.rows(live: live, scheduled: passes, at: date, limit: Self.rowLimit, starred: starred)
    }
}

/// One snapshot file per station in the App Group container.
enum StationSnapshotStore {
    private static func fileURL(stopId: Int) -> URL? {
        FileManager.default
            .containerURL(forSecurityApplicationGroupIdentifier: AppGroup.id)?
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
