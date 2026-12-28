import Foundation

/// Backs the Schedules tab list: one bulk fetch of today's rows for every line
/// (replacing ~170 per-line calls). The timetables saved on the phone show
/// until it answers. When it fails (offline), rows fall back to the lazy
/// per-line path.
@MainActor
final class SchedulesViewModel: ObservableObject {
    @Published private var summaries: [Int: RouteScheduleSummary] = [:]
    @Published private(set) var loaded: Set<Int> = []
    /// The service day the summaries are for; `follow(_:)` moves it on at 03:00.
    @Published private(set) var day = ServiceDay.current
    /// Rows showing the backend's timetable, not just the cached one.
    private var refreshed: Set<Int> = []

    private weak var repository: TransitDataRepository?
    private var inFlight: Set<Int> = []
    private var bulkLoad = SharedLoad()
    private var savedLoad = SharedLoad()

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
        let day = day
        async let saved: Void = showSaved(on: day)
        await bulkLoad.run { [self] in
            guard let repository,
                  let rows = await repository.fetchDaySchedules(serviceDay: day.rawValue),
                  !rows.isEmpty
            else { return false }
            let today = await Self.summaries(of: rows)
            guard day == self.day else { return false }
            show(today, for: repository.routes)
            refreshed.formUnion(repository.routes.map(\.routeId))
            return true
        }
        await saved
    }

    /// The saved timetables, all at once so the board sorts once, for the lines
    /// showing nothing yet. With no lines to show them on it stays retryable:
    /// the first rows to appear ask again.
    private func showSaved(on day: ServiceDay) async {
        await savedLoad.run { [self] in
            guard let repository, !repository.routes.isEmpty else { return false }
            let saved = await repository.cachedSchedules()
            let today = await Self.summaries(of: saved.filter { $0.serviceDay == day.rawValue })
            let names = Set(saved.map(\.routeShortName))
            let routes = repository.routes.filter { names.contains($0.shortName) && !loaded.contains($0.routeId) }
            guard day == self.day else { return false }
            if !routes.isEmpty {
                show(today, for: routes)
            }
            return true
        }
    }

    private static func summaries(of rows: [PlainSchedule]) async -> [String: RouteScheduleSummary] {
        await Task.detached(priority: .userInitiated) {
            Dictionary(rows.map { ($0.routeShortName, RouteScheduleSummary($0)) },
                       uniquingKeysWith: { first, _ in first })
        }.value
    }

    /// Publishes `routes` as loaded together; one missing from `today` doesn't run.
    private func show(_ today: [String: RouteScheduleSummary], for routes: [Route]) {
        var updated = summaries
        for route in routes {
            updated[route.routeId] = today[route.shortName]
        }
        summaries = updated
        loaded.formUnion(routes.map(\.routeId))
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

    /// A new service day started: every summary is the old day's, so start over.
    func follow(_ day: ServiceDay) async {
        guard day != self.day else { return }
        self.day = day
        summaries = [:]
        loaded = []
        refreshed = []
        bulkLoad = SharedLoad()
        savedLoad = SharedLoad()
        await loadAll()
    }

    private func show(_ rows: [PlainSchedule], for routeId: Int) {
        summaries[routeId] = rows
            .first { $0.serviceDay == day.rawValue }
            .map(RouteScheduleSummary.init)
        loaded.insert(routeId)
    }
}
