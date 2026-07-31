import UIKit

/// Exists for one reason: visit monitoring relaunches a terminated app, and the
/// pending visit event is only delivered if the `CLLocationManager` is recreated
/// in that same launch — which has to happen here, before SwiftUI settles.
final class AppDelegate: NSObject, UIApplicationDelegate {
    func application(
        _: UIApplication,
        didFinishLaunchingWithOptions launchOptions: [UIApplication.LaunchOptionsKey: Any]? = nil
    ) -> Bool {
        if launchOptions?[.location] != nil || UserDefaults.standard.bool(forKey: "fridayReminder") {
            HomeInferenceService.shared.start()
        }
        return true
    }
}
