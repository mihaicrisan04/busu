import Observation

/// "On your Lock Screen" in the map's status slot, for the station that
/// opening its screen just put there. It's gone once dismissed or once that
/// station is off the Lock Screen.
@MainActor @Observable
final class LockScreenAnnouncement {
    static let shared = LockScreenAnnouncement()

    private var station: PlainStop?

    private init() {}

    /// The announced station, while it's still the one on the Lock Screen.
    var shown: PlainStop? {
        station.flatMap { LiveActivityController.shared.watchedStopId == $0.stopId ? $0 : nil }
    }

    func show(_ station: PlainStop) {
        self.station = station
    }

    func dismiss() {
        station = nil
    }
}
