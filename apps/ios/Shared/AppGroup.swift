import Foundation

/// The App Group the app and its widgets share: its id and its defaults.
enum AppGroup {
    static let id = Bundle.main.requiredString("BusuAppGroup")
    static let defaults = UserDefaults(suiteName: id)
}
