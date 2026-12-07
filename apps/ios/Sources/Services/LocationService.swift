import CoreLocation
import Observation

/// The app's location stream: a when-in-use `CLServiceSession` plus a filtered
/// `CLLocationUpdate.liveUpdates()` task. Start/stop with map visibility so the
/// stream never runs in the background. Publishes the latest good fix and the
/// denial state; the map's blue dot itself is MapKit's own (`showsUserLocation`).
@MainActor
@Observable
final class LocationService {
    private(set) var latest: CLLocation?
    private(set) var denied = false

    private var session: CLServiceSession?
    private var task: Task<Void, Never>?

    func start() {
        guard task == nil else { return }
        session = CLServiceSession(authorization: .whenInUse)
        task = Task {
            do {
                for try await update in CLLocationUpdate.liveUpdates() {
                    denied = update.authorizationDenied || update.authorizationDeniedGlobally
                    guard let location = update.location, Self.isUsable(location) else { continue }
                    latest = location
                }
            } catch is CancellationError {
            } catch {
                // stream ended on a CoreLocation error; a restart comes with the
                // next start() (map re-appear)
                task = nil
            }
        }
    }

    func stop() {
        task?.cancel()
        task = nil
        session?.invalidate()
        session = nil
    }

    /// Reject invalid, imprecise (≥100 m) and stale (>15 s) fixes.
    private static func isUsable(_ location: CLLocation) -> Bool {
        location.horizontalAccuracy >= 0
            && location.horizontalAccuracy < 100
            && -location.timestamp.timeIntervalSinceNow < 15
    }

    /// Location is already allowed, so `start()` won't ask for it.
    static var isAuthorized: Bool {
        [.authorizedWhenInUse, .authorizedAlways].contains(CLLocationManager().authorizationStatus)
    }

    /// Rough Cluj-Napoca bounding box — gates launch auto-centering so a user
    /// (or reviewer) outside the city never gets dumped on an empty map.
    nonisolated static func isInCluj(_ coordinate: CLLocationCoordinate2D) -> Bool {
        City.bounds.latitude.contains(coordinate.latitude)
            && City.bounds.longitude.contains(coordinate.longitude)
    }
}
