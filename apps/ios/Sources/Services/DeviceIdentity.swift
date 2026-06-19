import Foundation
import UIKit

/// Stable per-install identifier — the anonymous key for backend-synced user
/// data (preferences today, favourites once they move to Convex) until Clerk
/// auth lands and these key off the Clerk user id instead. See clerk-auth.md.
enum DeviceIdentity {
    private static let key = "busu.deviceId"

    /// Seeded from `identifierForVendor`, then persisted — so it survives the rare
    /// cases where that value is nil or changes (e.g. all vendor apps deleted).
    static let current: String = {
        let defaults = UserDefaults.standard
        if let existing = defaults.string(forKey: key) {
            return existing
        }
        let id = UIDevice.current.identifierForVendor?.uuidString ?? UUID().uuidString
        defaults.set(id, forKey: key)
        return id
    }()
}
