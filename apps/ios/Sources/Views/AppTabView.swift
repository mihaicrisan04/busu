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

    var body: some View {
        TabView(selection: $selectedTab) {
            Tab("Map", systemImage: "map.fill", value: AppTab.map) {
                MapScreen(mapVM: mapVM)
                    .tint(.accentColor)
            }
            .accessibilityIdentifier("tab_map")
            Tab("Schedules", systemImage: "clock.fill", value: AppTab.schedules) {
                SchedulesView(onShowMap: showOnMap)
                    .tint(.accentColor)
            }
            .accessibilityIdentifier("tab_schedules")
            // News tab hidden until the feature is developed.
            // Tab("News", systemImage: "newspaper.fill", value: AppTab.news) {
            //     NewsView()
            // }
            Tab("Search", systemImage: "magnifyingglass", value: AppTab.search, role: .search) {
                SearchView(onShowMap: showOnMap)
                    .tint(.accentColor)
            }
            .accessibilityIdentifier("tab_search")
        }
        // brand purple for the selected tab only — each tab's content resets to
        // the app accent so the tint doesn't leak into the screens
        .tint(Color.forRouteType(11))
        .sensoryFeedback(.selection, trigger: selectedTab)
        .onChange(of: selectedTab) { _, tab in Telemetry.track(.tabViewed(tab)) }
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
}
