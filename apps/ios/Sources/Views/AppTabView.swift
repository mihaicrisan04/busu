import SwiftUI

enum AppTab: String {
    case map
    case schedules
    /// case news // hidden until the news feature is built out
    case search
}

/// Root navigation: native `TabView` with Map + Schedules, plus a separated search
/// tab (`role: .search`) that the system pins to the bottom-right on iOS 26.
/// Everything opens on the map: a line or a station picked in Schedules or
/// Search switches to the map with it in the map's sheet.
struct AppTabView: View {
    @Environment(TransitDataRepository.self) private var repository
    @State private var mapVM = MapViewModel()
    @State private var selectedTab: AppTab = .map
    @State private var linkedStopId: Int?
    @State private var searchMode = SearchView.Mode.lines

    var body: some View {
        let _: Void = RenderProbe.hit("AppTabView")
        TabView(selection: $selectedTab) {
            Tab("Map", systemImage: "map.fill", value: AppTab.map) {
                MapScreen(mapVM: mapVM, linkedStopId: $linkedStopId)
                    .tint(.accentColor)
            }
            Tab("Schedules", systemImage: "clock.fill", value: AppTab.schedules) {
                SchedulesView(
                    onShowLine: { showLine($0, direction: $1, from: .schedules) },
                    onShowStation: { showStation($0, from: .favorites) }
                )
                .tint(.accentColor)
            }
            // News tab hidden until the feature is developed.
            // Tab("News", systemImage: "newspaper.fill", value: AppTab.news) {
            //     NewsView()
            // }
            Tab("Search", systemImage: "magnifyingglass", value: AppTab.search, role: .search) {
                SearchView(
                    onShowLine: { showLine($0, from: .search) },
                    onShowStation: { showStation($0, from: .search) },
                    mode: $searchMode
                )
                .tint(.accentColor)
            }
        }
        // brand purple for the selected tab only — each tab's content resets to
        // the app accent so the tint doesn't leak into the screens
        .tint(Color.brandAccent)
        .environment(\.openStationSearch, OpenStationSearchAction {
            searchMode = .stations
            selectedTab = .search
        })
        .sensoryFeedback(.selection, trigger: selectedTab)
        .onChange(of: selectedTab) { _, tab in Telemetry.track(.tabViewed(tab)) }
        .onOpenURL { url in
            if PlusPaywallPresenter.handles(url) {
                PlusPaywallPresenter.open(url)
                return
            }
            guard let stopId = StationLink.stopId(in: url) else { return }
            linkedStopId = stopId
            selectedTab = .map
        }
        .task {
            mapVM.bind(to: repository)
            repository.start()
        }
    }

    private func showLine(_ route: Route, direction: Int? = nil, from origin: AnalyticsEvent.LineViewOrigin) {
        mapVM.openLine(route, direction: direction, from: origin)
        selectedTab = .map
    }

    private func showStation(_ station: PlainStop, from origin: AnalyticsEvent.StopViewOrigin) {
        mapVM.openStation(station, from: origin)
        selectedTab = .map
    }
}

/// Opens Search on its Stations list: What's New's "Find a station". Each host
/// above it wraps it to close itself first, so the switch never happens under
/// a sheet.
struct OpenStationSearchAction {
    let action: @MainActor () -> Void

    @MainActor func callAsFunction() {
        action()
    }
}

extension EnvironmentValues {
    @Entry var openStationSearch: OpenStationSearchAction?
}
