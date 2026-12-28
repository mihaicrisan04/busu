import Foundation
import WidgetKit

/// Keeps the widgets' copy of every line's timetable in the App Group: brought
/// up to date at most twice a day by downloading what changed, or in full on
/// demand from Settings, with the favourites order rewritten whenever it
/// changes. The widgets never call the network for schedules. The app's own saved
/// timetables are renewed with it.
@MainActor
enum WidgetTimetableSync {
    static let maxAge: TimeInterval = 12 * 60 * 60

    /// Rebuilds when the saved copy is missing, older than `maxAge`, or `force`d.
    /// Returns false when the fetch failed; the previous copy stays in place.
    @discardableResult
    static func refresh(using repository: TransitDataRepository, force: Bool = false) async -> Bool {
        let savedAt = WidgetTimetableStore.savedAt
        if !force, let savedAt, (0 ..< maxAge).contains(Date().timeIntervalSince(savedAt)) {
            return true
        }
        guard let rows = await currentRows(using: repository, full: force || savedAt == nil) else {
            return false
        }
        await repository.saveSchedules(rows)
        return save(WidgetTimetable(rows: rows))
    }

    /// Every line's current rows: the saved ones with what changed since, or all
    /// of them when `full` or there is no usable copy. nil when the fetch failed
    /// or came back with no timetables at all.
    static func currentRows(
        using repository: TransitDataRepository,
        full: Bool,
        file: URL = SavedTimetables.defaultFile
    ) async -> [PlainSchedule]? {
        let saved = full ? nil : await SavedTimetables.load(from: file)
        guard let changes = await repository.fetchScheduleChanges(since: saved?.rows ?? []) else { return nil }
        let rows = changes.applied(to: saved?.rows ?? [])
        guard !rows.isEmpty else { return nil }
        await SavedTimetables(downloadedAt: saved?.downloadedAt ?? .now, rows: rows).save(to: file)
        return rows
    }

    static func updateFavorites(_ shortNames: [String]) {
        guard WidgetTimetableStore.favorites != shortNames else { return }
        WidgetTimetableStore.favorites = shortNames
        WidgetCenter.shared.reloadAllTimelines()
    }

    @discardableResult
    private static func save(_ timetable: WidgetTimetable) -> Bool {
        do {
            try WidgetTimetableStore.save(timetable)
            WidgetCenter.shared.reloadAllTimelines()
            return true
        } catch {
            Telemetry.report(error, "widget.timetable")
            return false
        }
    }
}

/// The rows behind the widgets' timetable as the backend served them, so a
/// refresh can ask for what changed since. Losing this file costs one full download.
struct SavedTimetables: Codable {
    /// When every row was last downloaded together.
    let downloadedAt: Date
    let rows: [PlainSchedule]

    /// A copy is only patched for this long, then downloaded whole again: a
    /// change that ever slipped past the versions can't stay wrong for good.
    static let maxAge: TimeInterval = 7 * 24 * 60 * 60

    static let defaultFile = URL.cachesDirectory.appending(path: "timetables-v1.json")

    /// nil when missing, unreadable or due a full download.
    nonisolated static func load(from file: URL, now: Date = .now) async -> SavedTimetables? {
        guard let data = try? Data(contentsOf: file),
              let saved = try? JSONDecoder().decode(SavedTimetables.self, from: data),
              (0 ..< maxAge).contains(now.timeIntervalSince(saved.downloadedAt))
        else { return nil }
        return saved
    }

    nonisolated func save(to file: URL) async {
        do {
            try JSONEncoder().encode(self).write(to: file, options: .atomic)
        } catch {
            Telemetry.report(error, "cache.timetables")
        }
    }
}

extension WidgetTimetable {
    /// Folds per-day rows into one entry per line, named by its earliest service day.
    init(rows: [PlainSchedule], updatedAt: Date = Date()) {
        let byDay = rows.sorted { (ServiceDay(rawValue: $0.serviceDay) ?? .sunday) < (ServiceDay(rawValue: $1.serviceDay) ?? .sunday) }
        let byLine = Dictionary(grouping: byDay, by: \.routeShortName)
        self.init(
            updatedAt: updatedAt,
            lines: byLine.map { name, days in
                let first = days[0]
                return Line(shortName: name, terminals: [
                    Terminal(
                        name: first.inStopName,
                        departures: Dictionary(days.map { ($0.serviceDay, $0.inDepartures) }) { first, _ in first }
                    ),
                    Terminal(
                        name: first.outStopName,
                        departures: Dictionary(days.map { ($0.serviceDay, $0.outDepartures) }) { first, _ in first }
                    )
                ])
            }
        )
    }
}
