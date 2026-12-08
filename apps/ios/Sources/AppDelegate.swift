import UIKit
import UserNotifications

/// Exists for three reasons: visit monitoring relaunches a terminated app and the
/// pending visit event is only delivered if the `CLLocationManager` is recreated
/// in that same launch, foreground notification presentation needs a
/// `UNUserNotificationCenterDelegate` (without one, iOS silently swallows any
/// notification that fires while the app is open), and the station board turns
/// sideways through `OrientationLock`.
final class AppDelegate: NSObject, UIApplicationDelegate, UNUserNotificationCenterDelegate {
    func application(
        _: UIApplication,
        didFinishLaunchingWithOptions launchOptions: [UIApplication.LaunchOptionsKey: Any]? = nil
    ) -> Bool {
        UNUserNotificationCenter.current().delegate = self
        if launchOptions?[.location] != nil
            || UserDefaults.standard.bool(forKey: NotificationService.enabledKey) {
            HomeInferenceService.shared.start()
        }
        return true
    }

    func application(_: UIApplication, supportedInterfaceOrientationsFor _: UIWindow?) -> UIInterfaceOrientationMask {
        OrientationLock.mask
    }

    func userNotificationCenter(
        _: UNUserNotificationCenter,
        willPresent _: UNNotification
    ) async -> UNNotificationPresentationOptions {
        [.banner, .sound, .list]
    }

    func userNotificationCenter(_: UNUserNotificationCenter, didReceive response: UNNotificationResponse) async {
        await MainActor.run {
            WhatsNewStore.shared.isDeferredThisLaunch = true
            AppTips.isQuietSession = true
        }
        if response.notification.request.identifier.hasPrefix(NotificationService.idPrefix) {
            Telemetry.track(.fridayReminderOpened)
        }
    }
}
