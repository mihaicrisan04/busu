import SwiftUI

enum AppTab: Hashable {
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

    var body: some View {
        TabView(selection: $selectedTab) {
            Tab("Map", systemImage: "map.fill", value: AppTab.map) {
                MapScreen(mapVM: mapVM)
            }
            Tab("Schedules", systemImage: "clock.fill", value: AppTab.schedules) {
                SchedulesView(onShowMap: showOnMap)
            }
            // News tab hidden until the feature is developed.
            // Tab("News", systemImage: "newspaper.fill", value: AppTab.news) {
            //     NewsView()
            // }
            Tab("Search", systemImage: "magnifyingglass", value: AppTab.search, role: .search) {
                SearchView(onShowMap: showOnMap)
            }
        }
        .sensoryFeedback(.selection, trigger: selectedTab)
        .task {
            mapVM.bind(to: repository)
            repository.start()
        }
    }

    private func showOnMap(_ selection: RouteSelection) {
        if let route = repository.route(for: selection.routeId) {
            mapVM.selectLine(route)
        }
        mapVM.routeDetent = MapViewModel.lowDetent // keep the framed route visible
        selectedTab = .map
    }
}
