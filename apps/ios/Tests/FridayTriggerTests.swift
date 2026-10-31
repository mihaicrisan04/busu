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

    // MARK: - Vinerea Verde pill

    @Test func announcesDuringFridayServiceHours() {
        #expect(FridayTrigger.shouldAnnounce(now: date("2026-07-31 09:00"), lastShown: nil))
        #expect(FridayTrigger.shouldAnnounce(now: date("2026-07-31 18:30"), lastShown: nil))
    }

    @Test func announceWindowFollowsServiceHoursInSummer() {
        // EEST: service hours 03:00–20:00 UTC are 06:00–23:00 in Cluj
        #expect(!FridayTrigger.shouldAnnounce(now: date("2026-07-31 05:59"), lastShown: nil))
        #expect(FridayTrigger.shouldAnnounce(now: date("2026-07-31 06:00"), lastShown: nil))
        #expect(FridayTrigger.shouldAnnounce(now: date("2026-07-31 22:59"), lastShown: nil))
        #expect(!FridayTrigger.shouldAnnounce(now: date("2026-07-31 23:00"), lastShown: nil))
    }

    @Test func announceWindowFollowsServiceHoursInWinter() {
        // EET: 05:00–22:00 in Cluj
        #expect(!FridayTrigger.shouldAnnounce(now: date("2026-11-06 04:59"), lastShown: nil))
        #expect(FridayTrigger.shouldAnnounce(now: date("2026-11-06 05:00"), lastShown: nil))
        #expect(FridayTrigger.shouldAnnounce(now: date("2026-11-06 21:59"), lastShown: nil))
        #expect(!FridayTrigger.shouldAnnounce(now: date("2026-11-06 22:00"), lastShown: nil))
    }

    @Test func noAnnouncementOnOtherDays() {
        #expect(!FridayTrigger.shouldAnnounce(now: date("2026-07-30 09:00"), lastShown: nil)) // thursday
        #expect(!FridayTrigger.shouldAnnounce(now: date("2026-08-01 09:00"), lastShown: nil)) // saturday
    }

    @Test func announcesOncePerFriday() {
        let now = date("2026-07-31 15:00")
        #expect(!FridayTrigger.shouldAnnounce(now: now, lastShown: "2026-07-31"))
        #expect(FridayTrigger.shouldAnnounce(now: now, lastShown: "2026-07-24"))
    }

    // MARK: - Vinerea Verde green

    @Test func greenAllOfFridayInClujTime() {
        #expect(BrandTone.on(date("2026-11-05 23:59")) == .purple) // thursday
        #expect(BrandTone.on(date("2026-11-06 00:00")) == .green) // friday
        #expect(BrandTone.on(date("2026-11-06 23:59")) == .green)
        #expect(BrandTone.on(date("2026-11-07 00:00")) == .purple) // saturday
    }

    @Test func greenFollowsClujNotTheDeviceZone() {
        // 22:30 UTC thursday is 00:30 friday in Cluj (EET)
        var utc = Calendar(identifier: .gregorian)
        utc.timeZone = TimeZone(identifier: "UTC")!
        let lateUTC = utc.date(from: DateComponents(year: 2026, month: 11, day: 5, hour: 22, minute: 30))!
        #expect(BrandTone.on(lateUTC) == .green)
    }

    @Test func nextDayStartIsClujMidnight() {
        #expect(FridayTrigger.nextDayStart(after: date("2026-11-05 23:59")) == date("2026-11-06 00:00"))
        #expect(FridayTrigger.nextDayStart(after: date("2026-11-06 00:00")) == date("2026-11-07 00:00"))
    }

    @Test func greenSwitchOffKeepsPurple() {
        #expect(BrandTone.resolve(forced: nil, greenOnFridays: true, today: .green) == .green)
        #expect(BrandTone.resolve(forced: nil, greenOnFridays: false, today: .green) == .purple)
        #expect(BrandTone.resolve(forced: .green, greenOnFridays: true, today: .purple) == .green) // developer pin stands in for the day
        #expect(BrandTone.resolve(forced: .green, greenOnFridays: false, today: .purple) == .purple)
    }
}
