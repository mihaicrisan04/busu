import SwiftUI

/// Loads the data the full-screen line detail needs — both directions' stops, and
/// the timetable — mirroring the map's detail load (no shapes; there's no map
/// here).
@MainActor
final class LineDetailViewModel: ObservableObject {
    @Published var bundle: RouteBundle?
    @Published var directionStops: [Int: [PlainStopWithTime]] = [:]
    @Published var stopRoutes: [Int: [ConnectingRoute]] = [:]
    @Published var schedule: [PlainSchedule] = []
    @Published var isLoading = true

    private let details = SharedLoad()
    private var hasFreshSchedule = false

    /// Runs on appear and on every recovery; reruns until one pass loads the
    /// bundle, every direction's stops, the timetable and the connections.
    func load(selection: RouteSelection, repository: TransitDataRepository) async {
        await details.run { [self] in
            let needsSchedule = !hasFreshSchedule
            async let scheduleLoad = needsSchedule
                ? repository.fetchRouteSchedule(routeShortName: selection.shortName)
                : nil
            if self.schedule.isEmpty {
                self.schedule = await repository.cachedRouteSchedule(routeShortName: selection.shortName)
            }
            let bundle = await repository.fetchRouteBundle(
                routeId: selection.routeId,
                tripId: selection.tripId,
                includeShapes: false
            )
            let schedule = await scheduleLoad
            if let bundle {
                self.bundle = bundle
                if let activeDir = bundle.activeTrip?.directionId {
                    directionStops[activeDir] = bundle.stops
                }
            }
            if let schedule {
                self.schedule = schedule
                hasFreshSchedule = true
            }
            isLoading = false
            guard let bundle else { return false }

            // preload the other directions' stops so the sheet can page between them
            for trip in bundle.trips where directionStops[trip.directionId] == nil {
                if let other = await repository.fetchRouteBundle(
                    routeId: selection.routeId, tripId: trip.tripId, includeShapes: false
                ) {
                    directionStops[trip.directionId] = other.stops
                }
            }
            let stopIds = Set(directionStops.values.flatMap { $0.map(\.stopId) })
            guard let connections = await repository.fetchStopRoutes(stopIds: Array(stopIds)) else { return false }
            stopRoutes = connections
            let hasEveryDirection = Set(bundle.trips.map(\.directionId)).isSubset(of: directionStops.keys)
            return hasFreshSchedule && hasEveryDirection
        }
    }
}

/// Full-screen line detail for the Schedules tab — reuses the map's `RouteSheet`
/// (no live vehicle) so it matches tapping a bus on the map. Opens on the
/// direction the schedules row was showing.
struct LineDetailView: View {
    let selection: RouteSelection
    var initialDirection: Int = 0
    /// "View on map" tapped — the host dismisses the whole cover stack and lands
    /// the map on this line. Passed down unchanged to nested connection covers.
    var onShowMap: ((RouteSelection) -> Void)?
    let onClose: () -> Void

    @EnvironmentObject private var repository: TransitDataRepository
    @EnvironmentObject private var favorites: FavoritesManager
    @StateObject private var vm = LineDetailViewModel()
    @State private var connection: RouteSelection?

    var body: some View {
        RouteSheet(
            selection: selection,
            source: .schedules,
            route: repository.route(for: selection.routeId),
            bundle: vm.bundle,
            vehicle: nil,
            directionStops: vm.directionStops,
            stopRoutes: vm.stopRoutes,
            schedule: vm.schedule,
            isLoading: vm.isLoading,
            isFavorite: favorites.isFavorite(routeId: selection.routeId),
            onToggleFavorite: {
                favorites.toggleFavorite(
                    routeId: selection.routeId,
                    shortName: selection.shortName,
                    routeColor: selection.routeColorHex,
                    routeType: selection.routeType,
                    shapeId: vm.bundle?.activeTrip?.shapeId
                )
            },
            onClose: onClose,
            onShowMap: onShowMap.map { show in { show(selection) } },
            onSelectRoute: { routeId in
                if let route = repository.route(for: routeId) {
                    connection = RouteSelection(route: route)
                }
            },
            onFocusStop: { _ in }, // no map on the schedules tab; content replaces in place
            onSelectArrival: { arrival in
                // no map here — drill into the tapped bus's line detail
                if let route = repository.route(for: arrival.routeId) {
                    connection = RouteSelection(route: route)
                }
            },
            onDirectionChange: { _ in }, // no map to re-highlight on the schedules tab
            initialDirection: initialDirection
        )
        .fontDesign(.rounded)
        .accessibilityElement(children: .contain)
        .accessibilityIdentifier("line_detail")
        .task(id: repository.recoveryToken) { await vm.load(selection: selection, repository: repository) }
        // tapping a connecting line drills into its own detail
        .fullScreenCover(item: $connection) { selection in
            LineDetailView(selection: selection, onShowMap: onShowMap) { connection = nil }
        }
    }
}
