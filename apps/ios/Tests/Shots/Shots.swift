@testable import Busu
import SwiftUI

/// A station would start a Live Activity as it opens.
private let keepsOffLockScreen = [StationArrivalsSheet.opensOnLockScreenKey: false]

/// Every picture `mise run ios:shots` draws. A new one is another `Shot` here,
/// over data from `ShotData`; `apps/android` draws the same screens and states.
extension Shot {
    static let all: [Shot] = [
        Shot("station", "arrivals", isSheet: true, preferences: keepsOffLockScreen) { station },
        Shot(
            "station", "empty", isSheet: true, preferences: keepsOffLockScreen,
            override: StateOverride(forceEmpty: true)
        ) { station },
        Shot(
            "station", "offline", isSheet: true, preferences: keepsOffLockScreen,
            override: StateOverride(liveStatus: .offline)
        ) { station },
        Shot("line", "timetable", isSheet: true) { line(RouteSelection(route: ShotData.line)) },
        Shot("line", "bus", isSheet: true, height: 1180) { line(RouteSelection(vehicle: ShotData.bus)) },
        Shot("search", "lines") { search("") },
        Shot("search", "results") { search("2") },
        Shot("search", "nomatch") { search("99") },
        Shot("settings", "gift", isSheet: true, height: 2060) { SettingsView() },
        Shot("paywall", "plans") { paywall(.free) },
        Shot("paywall", "gift", height: 1700) { paywall(.gift) }
    ]
}

@MainActor private extension Shot {
    static var station: some View {
        StationArrivalsSheet(
            station: ShotData.station, onSelect: { _ in }, onBack: nil, onClose: {}, onVehicles: { _ in }, onLines: { _ in }
        )
    }

    static func line(_ selection: RouteSelection) -> some View {
        RouteSheet(
            content: RouteSheet.Content(
                selection: selection,
                route: ShotData.line,
                bundle: nil,
                liveVehicleId: selection.tappedVehicleId,
                directionStops: ShotData.stops,
                stopRoutes: ShotData.connections,
                schedule: ShotData.schedule,
                isLoading: false,
                isFavorite: true,
                showsTickets: true,
                initialDirection: 0
            ),
            actions: RouteSheet.Actions(
                onToggleFavorite: {}, onBack: nil, onClose: {}, onSelectRoute: { _ in }, onSelectStop: { _ in },
                onDirectionChange: { _ in }, onPeekHeightChange: { _ in }, busStopMinutes: { ShotData.busMinutes }
            )
        )
    }

    static func search(_ query: String) -> some View {
        SearchView(onShowLine: { _ in }, onShowStation: { _ in }, mode: .constant(.lines), initialQuery: query)
    }

    static func paywall(_ preset: PaywallPreset) -> some View {
        PlusPaywallView(model: PlusPaywallModel(trigger: .settings, preset: preset), onClose: {}, onHeroChange: { _ in })
    }
}
