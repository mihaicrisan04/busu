import SwiftUI

/// How the base map is drawn under the buses, picked from the map's map type button.
enum MapType: String, CaseIterable, Identifiable {
    case simple
    case traffic

    var id: Self {
        self
    }

    var title: LocalizedStringKey {
        switch self {
        case .simple: "Simple"
        case .traffic: "Traffic"
        }
    }

    var showsTraffic: Bool {
        self == .traffic
    }
}
