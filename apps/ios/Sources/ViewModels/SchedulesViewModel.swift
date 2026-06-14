import Foundation

/// Backs the Schedules tab list: lazily loads each line's today-timetable
/// summary (cache-first, once per line) as its row scrolls into view.
@MainActor
final class SchedulesViewModel: ObservableObject {
    @Published private(set) var summaries: [Int: RouteScheduleSummary] = [:]
    @Published private(set) var loaded: Set<Int> = []

    private weak var repository: TransitDataRepository?
    private var inFlight: Set<Int> = []

    func bind(repository: TransitDataRepository) {
        self.repository = repository
    }

    func isLoaded(_ routeId: Int) -> Bool {
        loaded.contains(routeId)
    }

    /// Loads today's summary for a line once. Lines with no CTP timetable load
    /// to "no summary" (marked loaded, absent from `summaries`).
    func load(route: LocalRoute) async {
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
