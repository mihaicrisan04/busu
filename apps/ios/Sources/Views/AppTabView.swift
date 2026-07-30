import SwiftUI

enum AppTab: Hashable {
    case map
    case schedules
    /// case news // hidden until the news feature is built out
    case search
}

/// Root navigation: native `TabView` with Map + Schedules, plus a separated search
/// tab (`role: .search`) that the system pins to the bottom-right on iOS 26.
/// Picking a line in search jumps to the map and selects it.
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
                SchedulesView()
            }
            // News tab hidden until the feature is developed.
            // Tab("News", systemImage: "newspaper.fill", value: AppTab.news) {
            //     NewsView()
            // }
            Tab("Search", systemImage: "magnifyingglass", value: AppTab.search, role: .search) {
                SearchView(
                    onSelect: { route in
                        mapVM.selectLine(route)
                        selectedTab = .map
                    },
                    onClose: { selectedTab = .map }
                )
            }
        }
        .sensoryFeedback(.selection, trigger: selectedTab)
        .task {
            mapVM.bind(to: repository)
            repository.start()
        }
    }
}
