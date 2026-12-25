import Foundation
import WidgetKit

/// Keeps the widgets' copy of every line's timetable in the App Group: rebuilt
/// from the backend at most twice a day (or on demand from Settings), with the
/// favourites order rewritten whenever it changes. The widgets never call the
/// network for schedules. The app's own saved timetables are renewed with it.
@MainActor
enum WidgetTimetableSync {
    static let maxAge: TimeInterval = 12 * 60 * 60

    /// Rebuilds when the saved copy is missing, older than `maxAge`, or `force`d.
    /// Returns false when a fetch failed; the previous copy stays in place.
    @discardableResult
    static func refresh(using repository: TransitDataRepository, force: Bool = false) async -> Bool {
        if !force, let savedAt = WidgetTimetableStore.savedAt, Date().timeIntervalSince(savedAt) < maxAge {
            return true
        }
        async let weekday = repository.fetchDaySchedules(serviceDay: ServiceDay.weekday.rawValue)
        async let saturday = repository.fetchDaySchedules(serviceDay: ServiceDay.saturday.rawValue)
        async let sunday = repository.fetchDaySchedules(serviceDay: ServiceDay.sunday.rawValue)
        guard let weekday = await weekday, let saturday = await saturday, let sunday = await sunday else {
            return false
        }
        let rows = weekday + saturday + sunday
        if !rows.isEmpty {
            await repository.saveSchedules(rows)
        }
        return save(WidgetTimetable(rows: rows))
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

extension WidgetTimetable {
    /// Folds per-day rows (`actions:getDaySchedules`) into one entry per line.
    init(rows: [PlainSchedule], updatedAt: Date = Date()) {
        let byLine = Dictionary(grouping: rows, by: \.routeShortName)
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
