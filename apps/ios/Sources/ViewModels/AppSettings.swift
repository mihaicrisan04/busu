import Foundation

/// How a single bus is drawn on the map. The interchange seam for marker styles:
/// add a case and a layout branch in `VehicleAnnotationView`.
enum VehiclePinStyle {
    case minimal // circle + number (default)
    case detailed // rounded rect + mode icon + number
}

/// App-wide user settings, persisted in `UserDefaults` only. Server sync (keyed
/// by the Clerk user) returns when auth lands; see BUSU-10.
@MainActor
final class AppSettings: ObservableObject {
    /// Drives every bus marker on the map.
    @Published var vehiclePinStyle: VehiclePinStyle {
        didSet { defaults.set(vehiclePinStyle == .detailed, forKey: cacheKey) }
    }

    /// Toggle bridge over the enum so the settings UI stays a simple switch while
    /// the model remains extensible.
    var detailedPins: Bool {
        get { vehiclePinStyle == .detailed }
        set { vehiclePinStyle = newValue ? .detailed : .minimal }
    }

    /// The base map under the buses.
    @Published var mapType: MapType {
        didSet { defaults.set(mapType.rawValue, forKey: mapTypeKey) }
    }

    /// The SMS and 24pay tiles lead an open line's sheet.
    @Published var showsBuyTickets: Bool {
        didSet { defaults.set(showsBuyTickets, forKey: BuyTicketsSection.shownKey) }
    }

    private let defaults = UserDefaults.standard
    private let cacheKey = "pref.detailedBusMarkers"
    private let mapTypeKey = "pref.mapType"

    init() {
        vehiclePinStyle = UserDefaults.standard.bool(forKey: cacheKey) ? .detailed : .minimal
        mapType = UserDefaults.standard.string(forKey: mapTypeKey).flatMap(MapType.init(rawValue:)) ?? .simple
        showsBuyTickets = UserDefaults.standard.object(forKey: BuyTicketsSection.shownKey) as? Bool ?? true
    }
}
