import Foundation

/// Backs the Schedules tab list: one bulk fetch of today's rows for every line
/// (replacing ~170 per-line calls). When the bulk fetch fails (offline), rows
/// fall back to the lazy per-line path, which serves the SwiftData cache.
@MainActor
final class SchedulesViewModel: ObservableObject {
    @Published private var summaries: [Int: RouteScheduleSummary] = [:]
    @Published private(set) var loaded: Set<Int> = []
    /// Rows showing the backend's timetable, not just the cached one.
    private var refreshed: Set<Int> = []

    private weak var repository: TransitDataRepository?
    private var inFlight: Set<Int> = []
    private let bulkLoad = SharedLoad()

    func bind(repository: TransitDataRepository) {
        self.repository = repository
    }

    func isLoaded(_ routeId: Int) -> Bool {
        let override = StateOverride.current
        return !override.holdLoading && (override.forceEmpty || loaded.contains(routeId))
    }

    func summary(for routeId: Int) -> RouteScheduleSummary? {
        StateOverride.current.forceEmpty ? nil : summaries[routeId]
    }

    /// One load of every line's today-summary, rerun on recovery until it
    /// succeeds. A failed or empty result marks nothing loaded, so the per-row
    /// fallback kicks in.
    func loadAll() async {
        await bulkLoad.run { [self] in
            guard let repository,
                  let rows = await repository.fetchDaySchedules(serviceDay: ServiceDay.current.rawValue),
                  !rows.isEmpty
            else { return false }
            let byShortName = Dictionary(rows.map { ($0.routeShortName, $0) },
                                         uniquingKeysWith: { first, _ in first })
            for route in repository.routes {
                if let today = byShortName[route.shortName] {
                    summaries[route.routeId] = RouteScheduleSummary(today)
                }
                loaded.insert(route.routeId)
                refreshed.insert(route.routeId)
            }
            return true
        }
    }

    /// Per-line fallback — only fires for rows the bulk load didn't cover, i.e.
    /// when it failed or a route has no matching row yet. A row waits for the
    /// bulk load's first try rather than racing it with a fetch of its own.
    /// Shows the cached timetable right away, then the current one; a failed
    /// fetch is retried on recovery, and with nothing cached leaves the row
    /// unloaded until then.
    func load(route: Route) async {
        if bulkLoad.state != .failed {
            await loadAll()
        }
        let id = route.routeId
        guard !refreshed.contains(id), !inFlight.contains(id), let repository else { return }
        inFlight.insert(id)
        defer { inFlight.remove(id) }
        let cached = await repository.cachedRouteSchedule(routeShortName: route.shortName)
        if !cached.isEmpty {
            show(cached, for: id)
        }
        if let rows = await repository.fetchRouteSchedule(routeShortName: route.shortName) {
            show(rows, for: id)
            refreshed.insert(id)
        }
    }

    private func show(_ rows: [PlainSchedule], for routeId: Int) {
        summaries[routeId] = rows
            .first { $0.serviceDay == ServiceDay.current.rawValue }
            .map(RouteScheduleSummary.init)
        loaded.insert(routeId)
    }
}
