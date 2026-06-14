import SwiftUI

/// Loads the data the full-screen line detail needs — bundle (no shapes; there's
/// no map here), stops, and timetable — mirroring the map's detail load.
@MainActor
final class LineDetailViewModel: ObservableObject {
    @Published var bundle: RouteBundle?
    @Published var stops: [PlainStopWithTime] = []
    @Published var stopRoutes: [Int: [ConnectingRoute]] = [:]
    @Published var schedule: [PlainSchedule] = []
    @Published var isLoading = true

    private var didLoad = false

    func load(selection: RouteSelection, repository: TransitDataRepository) async {
        guard !didLoad else { return }
        didLoad = true
        async let scheduleLoad = repository.fetchRouteSchedule(routeShortName: selection.shortName)
        let bundle = await repository.fetchRouteBundle(
            routeId: selection.routeId,
            tripId: selection.tripId,
            includeShapes: false
        )
        self.bundle = bundle
        stops = bundle?.stops ?? []
        schedule = await scheduleLoad
        isLoading = false
        stopRoutes = await repository.fetchStopRoutes(stopIds: stops.map(\.stopId))
    }

    /// Reload the opposite direction's bundle + stops (schedule is per-line).
    func flip(selection: RouteSelection, repository: TransitDataRepository) async {
        guard let currentDir = bundle?.activeTrip?.directionId else { return }
        let otherTripId = "\(selection.routeId)_\(1 - currentDir)"
        isLoading = true
        if let newBundle = await repository.fetchRouteBundle(
            routeId: selection.routeId,
            tripId: otherTripId,
            includeShapes: false
        ) {
            bundle = newBundle
            stops = newBundle.stops
        }
        isLoading = false
        stopRoutes = await repository.fetchStopRoutes(stopIds: stops.map(\.stopId))
    }
}

/// Full-screen line detail for the Schedules tab — reuses the map's `RouteSheet`
/// (no live vehicle) so it matches tapping a bus on the map.
struct LineDetailView: View {
    let selection: RouteSelection
    let onClose: () -> Void

    @EnvironmentObject private var repository: TransitDataRepository
    @EnvironmentObject private var favorites: FavoritesManager
    @StateObject private var vm = LineDetailViewModel()
    @State private var connection: RouteSelection?

    var body: some View {
        RouteSheet(
            selection: selection,
            route: repository.route(for: selection.routeId),
            bundle: vm.bundle,
            vehicle: nil,
            stops: vm.stops,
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
            onFlipDirection: { Task { await vm.flip(selection: selection, repository: repository) } },
            onSelectRoute: { routeId in
                if let route = repository.route(for: routeId) { connection = RouteSelection(route: route) }
            }
        )
        .fontDesign(.rounded)
        .task { await vm.load(selection: selection, repository: repository) }
        // tapping a connecting line drills into its own detail
        .fullScreenCover(item: $connection) { selection in
            LineDetailView(selection: selection) { connection = nil }
        }
    }
}
