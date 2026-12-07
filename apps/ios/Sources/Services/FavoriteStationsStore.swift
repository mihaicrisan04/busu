import Foundation
import Observation

/// A starred station, with the name it had when starred so its row draws
/// before the stop list loads.
struct FavoriteStation: Codable, Equatable, Identifiable {
    let stopId: Int
    let name: String

    var id: Int {
        stopId
    }
}

/// Starred stations, newest first. They never leave the phone: kept in the App
/// Group defaults, where the widgets can read them too.
@MainActor
@Observable
final class FavoriteStationsStore {
    private(set) var stations: [FavoriteStation] = []

    @ObservationIgnored private let defaults: UserDefaults
    private static let key = "favorites.stations"

    init(defaults: UserDefaults? = AppGroup.defaults) {
        self.defaults = defaults ?? .standard
        if let data = self.defaults.data(forKey: Self.key),
           let saved = try? JSONDecoder().decode([FavoriteStation].self, from: data) {
            stations = saved
        }
    }

    /// The stations the lists show.
    var listed: [FavoriteStation] {
        StateOverride.current.forceEmpty ? [] : stations
    }

    func isFavorite(_ stopId: Int) -> Bool {
        stations.contains { $0.stopId == stopId }
    }

    func toggle(stopId: Int, name: String) {
        if isFavorite(stopId) {
            stations.removeAll { $0.stopId == stopId }
        } else {
            stations.insert(FavoriteStation(stopId: stopId, name: name), at: 0)
            AppTips.favoriteWasAdded(station: true)
        }
        defaults.set(try? JSONEncoder().encode(stations), forKey: Self.key)
    }
}
