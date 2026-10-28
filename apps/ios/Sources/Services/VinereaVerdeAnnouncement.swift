import Foundation
import Observation

/// Whether the map's Vinerea Verde pill is up. It shows on the first map visit
/// of each Friday (in service hours), once the live status pill has cleared,
/// and a day stamp keeps later launches that Friday quiet.
@MainActor @Observable
final class VinereaVerdeAnnouncement {
    static let shared = VinereaVerdeAnnouncement()
    static let lastShownKey = "vinereaVerde.lastShown"

    private(set) var isShowing = false
    /// Settings → Developer asked for it, whatever the day or stamp.
    private(set) var isRequested = false

    private let defaults = UserDefaults.standard

    private init() {}

    func update(now: Date, status: LiveStatus, isMapVisible: Bool) {
        guard isMapVisible, !isShowing else { return }
        if isRequested {
            isRequested = false
            isShowing = true
        } else if status == .running,
                  FridayTrigger.shouldAnnounce(now: now, lastShown: defaults.string(forKey: Self.lastShownKey)) {
            defaults.set(NotificationService.dayStamp(for: now), forKey: Self.lastShownKey)
            isShowing = true
        }
    }

    func dismiss() {
        isShowing = false
    }

    #if DEBUG
        func requestPreview() {
            isRequested = true
        }
    #endif
}
