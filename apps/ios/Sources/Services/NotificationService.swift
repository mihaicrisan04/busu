import Foundation
import UserNotifications

/// Local-notification plumbing for the Vinerea Verde reminder (free public
/// transport in Cluj on Fridays). Two delivery paths share one notification:
/// a repeating Friday 07:30 fallback scheduled here, and an immediate fire from
/// the leave-home visit path. A `UserDefaults` day stamp keeps it to one per
/// Friday. Fully on-device — no push server involved.
enum NotificationService {
    static let enabledKey = "fridayReminder"
    static let idPrefix = "vinerea-verde"
    static let fallbackId = "\(idPrefix)-fallback"
    static let lastFiredKey = "friday.lastFired"

    /// Provisional authorization delivers quietly to Notification Center with no
    /// permission dialog. Returns false when the user has denied notifications.
    static func requestAuthorization() async -> Bool {
        let center = UNUserNotificationCenter.current()
        _ = try? await center.requestAuthorization(options: [.alert, .sound, .provisional])
        return await center.notificationSettings().authorizationStatus != .denied
    }

    static func isDenied() async -> Bool {
        await UNUserNotificationCenter.current().notificationSettings().authorizationStatus == .denied
    }

    // MARK: - Friday 07:30 fallback

    static func scheduleFridayFallback() async {
        var date = DateComponents()
        date.weekday = 6 // Friday
        date.hour = 7
        date.minute = 30
        let request = UNNotificationRequest(
            identifier: fallbackId,
            content: content(),
            trigger: UNCalendarNotificationTrigger(dateMatching: date, repeats: true)
        )
        try? await UNUserNotificationCenter.current().add(request)
    }

    static func cancelFridayFallback() {
        UNUserNotificationCenter.current()
            .removePendingNotificationRequests(withIdentifiers: [fallbackId])
    }

    /// Keep the pending fallback in sync with the toggle + current permission.
    /// Called on scene activation to heal drift (e.g. permission revoked in iOS
    /// Settings while the toggle stayed on).
    static func syncFallback(enabled: Bool) async {
        guard enabled else {
            cancelFridayFallback()
            return
        }
        let status = await UNUserNotificationCenter.current().notificationSettings()
            .authorizationStatus
        // re-arming on a Friday that already fired would bring back today's
        // 07:30 delivery; the next activation after midnight restores it
        if status == .denied || UserDefaults.standard.string(forKey: lastFiredKey) == dayStamp() {
            cancelFridayFallback()
        } else {
            await scheduleFridayFallback()
        }
    }

    // MARK: - Leave-home path

    /// Fire the reminder right now (visit path), cancel today's pending 07:30
    /// fallback so it doesn't arrive twice, and stamp the once-per-Friday guard.
    static func fireLeaveHomeNow() async {
        cancelFridayFallback()
        let request = UNNotificationRequest(
            identifier: "\(idPrefix)-\(dayStamp())",
            content: content(),
            trigger: nil
        )
        try? await UNUserNotificationCenter.current().add(request)
        UserDefaults.standard.set(dayStamp(), forKey: lastFiredKey)
    }

    static func dayStamp(for date: Date = .now) -> String {
        stampFormatter.string(from: date)
    }

    private static let stampFormatter: DateFormatter = {
        let formatter = DateFormatter()
        formatter.dateFormat = "yyyy-MM-dd"
        formatter.timeZone = FridayTrigger.timeZone
        return formatter
    }()

    private static func content() -> UNNotificationContent {
        let content = UNMutableNotificationContent()
        content.title = String(localized: "Vinerea Verde 🌿")
        content.body = String(localized: "Buses, trams and trolleybuses are free in Cluj today.")
        content.sound = .default
        return content
    }
}
