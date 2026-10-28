import Foundation

/// Pure Friday gates in Cluj time: the leave-home notification fires on a
/// Friday morning, the map's Vinerea Verde pill shows during Friday service
/// hours, each only once per Friday.
enum FridayTrigger {
    static let timeZone = TimeZone(identifier: "Europe/Bucharest")!

    static func shouldFire(
        now: Date,
        calendar: Calendar = clujCalendar,
        lastFired: String?
    ) -> Bool {
        let parts = calendar.dateComponents([.weekday, .hour], from: now)
        guard parts.weekday == 6, let hour = parts.hour, (5 ..< 12).contains(hour) else {
            return false
        }
        return lastFired != NotificationService.dayStamp(for: now)
    }

    static func shouldAnnounce(
        now: Date,
        calendar: Calendar = clujCalendar,
        lastShown: String?
    ) -> Bool {
        calendar.component(.weekday, from: now) == 6
            && LiveStatus.isServiceHours(now)
            && lastShown != NotificationService.dayStamp(for: now)
    }

    static var clujCalendar: Calendar {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = timeZone
        return calendar
    }
}
