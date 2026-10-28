import Foundation

/// Backs the Schedules tab list: one bulk fetch of today's rows for every line
/// (replacing ~170 per-line calls). When the bulk fetch fails (offline), rows
/// fall back to the lazy per-line path, which serves the SwiftData cache.
@MainActor
final class SchedulesViewModel: ObservableObject {
    @Published private var summaries: [Int: RouteScheduleSummary] = [:]
    @Published private(set) var loaded: Set<Int> = []

    private weak var repository: TransitDataRepository?
    private var inFlight: Set<Int> = []
    private var didLoadAll = false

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

    /// One-shot load of every line's today-summary. Empty result (offline /
    /// backend hiccup) marks nothing loaded, so the per-row fallback kicks in.
    func loadAll() async {
        guard !didLoadAll, let repository else { return }
        didLoadAll = true
        let rows = await repository.fetchDaySchedules(serviceDay: ServiceDay.current.rawValue)
        guard !rows.isEmpty else {
            didLoadAll = false // retry on next tab visit
            return
        }
        let byShortName = Dictionary(rows.map { ($0.routeShortName, $0) },
                                     uniquingKeysWith: { first, _ in first })
        for route in repository.routes {
            if let today = byShortName[route.shortName] {
                summaries[route.routeId] = RouteScheduleSummary(today)
            }
            loaded.insert(route.routeId)
        }
    }

    /// Per-line fallback (cache-first) — only fires for rows the bulk load
    /// didn't cover, i.e. when it failed or a route has no matching row yet.
    func load(route: Route) async {
        let id = route.routeId
        guard !loaded.contains(id), !inFlight.contains(id), let repository else { return }
        inFlight.insert(id)
        let rows = await repository.fetchRouteSchedule(routeShortName: route.shortName)
        if let today = rows.first(where: { $0.serviceDay == ServiceDay.current.rawValue }) {
            summaries[id] = RouteScheduleSummary(today)
        }
        loaded.insert(id)
        inFlight.remove(id)
    }
}
