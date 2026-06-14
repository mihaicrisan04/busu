import SwiftUI

/// Loads the data the full-screen line detail needs — bundle (no shapes; there's
/// no map here), stops, and timetable — mirroring the map's detail load.
@MainActor
final class LineDetailViewModel: ObservableObject {
    @Published var bundle: RouteBundle?
    @Published var stops: [PlainStopWithTime] = []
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

    var body: some View {
        RouteSheet(
            selection: selection,
            route: repository.route(for: selection.routeId),
            bundle: vm.bundle,
            vehicle: nil,
            stops: vm.stops,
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
            onClose: onClose
        )
        .fontDesign(.rounded)
        .task { await vm.load(selection: selection, repository: repository) }
    }
}
