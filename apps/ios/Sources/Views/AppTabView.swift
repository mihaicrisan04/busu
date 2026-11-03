import SwiftUI

enum AppTab: String {
    case map
    case schedules
    /// case news // hidden until the news feature is built out
    case search
}

/// Root navigation: native `TabView` with Map + Schedules, plus a separated search
/// tab (`role: .search`) that the system pins to the bottom-right on iOS 26.
/// Tapping a line anywhere opens its detail cover; "View on map" in that cover
/// lands here — switch to the map with the line selected.
struct AppTabView: View {
    @EnvironmentObject private var repository: TransitDataRepository
    @StateObject private var mapVM = MapViewModel()
    @State private var selectedTab: AppTab = .map
    @State private var linkedStopId: Int?

    var body: some View {
        TabView(selection: $selectedTab) {
            Tab("Map", systemImage: "map.fill", value: AppTab.map) {
                MapScreen(mapVM: mapVM, linkedStopId: $linkedStopId)
                    .tint(.accentColor)
            }
            Tab("Schedules", systemImage: "clock.fill", value: AppTab.schedules) {
                SchedulesView(onShowMap: showOnMap, onShowArrival: showOnMap)
                    .tint(.accentColor)
            }
            // News tab hidden until the feature is developed.
            // Tab("News", systemImage: "newspaper.fill", value: AppTab.news) {
            //     NewsView()
            // }
            Tab("Search", systemImage: "magnifyingglass", value: AppTab.search, role: .search) {
                SearchView(onShowMap: showOnMap, onShowArrival: showOnMap)
                    .tint(.accentColor)
            }
        }
        // brand purple for the selected tab only — each tab's content resets to
        // the app accent so the tint doesn't leak into the screens
        .tint(Color.brandAccent)
        .sensoryFeedback(.selection, trigger: selectedTab)
        .onChange(of: selectedTab) { _, tab in Telemetry.track(.tabViewed(tab)) }
        .onOpenURL { url in
            guard let stopId = StationLink.stopId(in: url) else { return }
            linkedStopId = stopId
            selectedTab = .map
        }
        .task {
            mapVM.bind(to: repository)
            repository.start()
        }
    }

    private func showOnMap(_ selection: RouteSelection) {
        if let route = repository.route(for: selection.routeId) {
            mapVM.selectLine(route)
        }
        mapVM.routeDetent = mapVM.lowDetent // keep the framed route visible
        selectedTab = .map
    }

    /// A bus tapped in a station sheet off the map: the map with that bus
    /// selected, or its line when the bus has gone from the feed.
    private func showOnMap(_ arrival: StopArrival) {
        if let vehicle = repository.vehicles.first(where: { $0.id == arrival.vehicleId }) {
            mapVM.selectVehicle(vehicle)
        } else if let route = repository.route(for: arrival.routeId) {
            mapVM.selectLine(route)
        }
        selectedTab = .map
    }
}
