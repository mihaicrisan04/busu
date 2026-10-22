import Foundation
import Testing
@testable import Busu

struct FridayTriggerTests {
    private let calendar = FridayTrigger.clujCalendar

    private func date(_ string: String) -> Date {
        let formatter = DateFormatter()
        formatter.dateFormat = "yyyy-MM-dd HH:mm"
        formatter.timeZone = FridayTrigger.timeZone
        return formatter.date(from: string)!
    }

    @Test func firesOnFridayMorning() {
        #expect(FridayTrigger.shouldFire(now: date("2026-07-31 07:00"), lastFired: nil))
    }

    @Test func windowEdges() {
        #expect(FridayTrigger.shouldFire(now: date("2026-07-31 05:00"), lastFired: nil))
        #expect(FridayTrigger.shouldFire(now: date("2026-07-31 11:59"), lastFired: nil))
        #expect(!FridayTrigger.shouldFire(now: date("2026-07-31 04:59"), lastFired: nil))
        #expect(!FridayTrigger.shouldFire(now: date("2026-07-31 12:00"), lastFired: nil))
    }

    @Test func notOnOtherWeekdays() {
        #expect(!FridayTrigger.shouldFire(now: date("2026-07-30 07:00"), lastFired: nil)) // thursday
        #expect(!FridayTrigger.shouldFire(now: date("2026-08-01 07:00"), lastFired: nil)) // saturday
    }

    @Test func oncePerFridayGuard() {
        let now = date("2026-07-31 08:00")
        #expect(!FridayTrigger.shouldFire(now: now, lastFired: "2026-07-31"))
        #expect(FridayTrigger.shouldFire(now: now, lastFired: "2026-07-24"))
    }

    @Test func dayStampUsesClujTime() {
        // 23:30 UTC thursday is 02:30 friday in Cluj (EEST)
        var utc = Calendar(identifier: .gregorian)
        utc.timeZone = TimeZone(identifier: "UTC")!
        let lateUTC = utc.date(from: DateComponents(year: 2026, month: 7, day: 30, hour: 23, minute: 30))!
        #expect(NotificationService.dayStamp(for: lateUTC) == "2026-07-31")
    }
}
