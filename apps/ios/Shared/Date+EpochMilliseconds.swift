import Foundation

extension Date {
    /// The backend's timestamps.
    init(epochMilliseconds: Double) {
        self.init(timeIntervalSince1970: epochMilliseconds / 1000)
    }
}
