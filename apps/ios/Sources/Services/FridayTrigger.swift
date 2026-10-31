import Foundation

/// Pure Friday gates in Cluj time: the leave-home notification fires on a
/// Friday morning, the map's Vinerea Verde pill shows during Friday service
/// hours, each only once per Friday, and the app wears green all Friday.
enum FridayTrigger {
    static let timeZone = TimeZone(identifier: "Europe/Bucharest")!

    static func shouldFire(
        now: Date,
        calendar: Calendar = clujCalendar,
        lastFired: String?
    ) -> Bool {
        guard isFriday(now, calendar: calendar), (5 ..< 12).contains(calendar.component(.hour, from: now)) else {
            return false
        }
        return lastFired != NotificationService.dayStamp(for: now)
    }

    static func shouldAnnounce(
        now: Date,
        calendar: Calendar = clujCalendar,
        lastShown: String?
    ) -> Bool {
        isFriday(now, calendar: calendar)
            && LiveStatus.isServiceHours(now)
            && lastShown != NotificationService.dayStamp(for: now)
    }

    static func isFriday(_ date: Date, calendar: Calendar = clujCalendar) -> Bool {
        calendar.component(.weekday, from: date) == 6
    }

    /// The next midnight in Cluj after `date`.
    static func nextDayStart(after date: Date, calendar: Calendar = clujCalendar) -> Date {
        calendar.startOfDay(for: calendar.date(byAdding: .day, value: 1, to: date)!)
    }

    static var clujCalendar: Calendar {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = timeZone
        return calendar
    }
}
