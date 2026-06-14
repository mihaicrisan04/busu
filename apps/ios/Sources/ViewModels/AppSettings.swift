import SwiftUI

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

/// App-wide user settings. In-memory only for now (resets each launch) — when we
/// want persistence, back these with `@AppStorage` or a synced backend pref
/// without touching call sites.
@MainActor
final class AppSettings: ObservableObject {
    @Published var vehiclePinStyle: VehiclePinStyle = .minimal

    /// Toggle bridge over the enum so the settings UI stays a simple switch while
    /// the model remains extensible.
    var detailedPins: Bool {
        get { vehiclePinStyle == .detailed }
        set { vehiclePinStyle = newValue ? .detailed : .minimal }
    }
}
