import Foundation

extension Int {
    /// Minutes in the app's short duration voice: "now", "4m", "1h 05m".
    var shortMinutes: String {
        guard self > 0 else { return String(localized: "now") }
        guard self >= 60 else { return String(localized: "\(self)m") }
        let minutes = String(format: "%02d", self % 60)
        return String(localized: "\(self / 60)h \(minutes)m")
    }
}
