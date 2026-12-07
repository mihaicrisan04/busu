import SwiftUI

/// App theme preference, persisted via `@AppStorage(AppAppearance.key)`. Applied
/// app-wide in `BusuApp`. (Full backend-backed preferences are a later plan.)
enum AppAppearance: String, CaseIterable, Identifiable {
    static let key = "appearance"

    case system
    case light
    case dark

    var id: String {
        rawValue
    }

    var label: LocalizedStringKey {
        switch self {
        case .system: "System"
        case .light: "Light"
        case .dark: "Dark"
        }
    }

    var colorScheme: ColorScheme? {
        switch self {
        case .system: nil
        case .light: .light
        case .dark: .dark
        }
    }
}
