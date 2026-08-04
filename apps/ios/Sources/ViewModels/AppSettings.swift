import Foundation

/// How a single bus is drawn on the map. The interchange seam for marker styles:
/// add a case + a layout branch in `VehicleAnnotationView` and it's wired
/// everywhere that iterates `allCases`.
enum VehiclePinStyle: String, CaseIterable, Identifiable {
    case minimal // circle + number (default)
    case detailed // rounded rect + mode icon + number

    var id: String {
        rawValue
    }

    var label: String {
        switch self {
        case .minimal: "Number only"
        case .detailed: "Icon + number"
        }
    }
}

/// App-wide user settings, persisted in `UserDefaults` only — nothing leaves the
/// device, which keeps the store's "Data Not Collected" claim true. Server sync
/// (keyed by the Clerk user) returns when auth lands; see clerk-auth-deferred.md.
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

    private let defaults = UserDefaults.standard
    private let cacheKey = "pref.detailedBusMarkers"

    init() {
        vehiclePinStyle = UserDefaults.standard.bool(forKey: cacheKey) ? .detailed : .minimal
    }
}
