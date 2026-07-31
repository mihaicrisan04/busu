import Foundation

/// Pure gate for the leave-home notification path: fire only on a Friday
/// morning in Cluj time, and only once per Friday.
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

    static var clujCalendar: Calendar {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = timeZone
        return calendar
    }
}
