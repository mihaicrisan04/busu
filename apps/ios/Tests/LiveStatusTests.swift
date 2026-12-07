import Foundation
import Testing
@testable import Busu

struct LiveStatusTests {
    private func utc(_ string: String) -> Date {
        let formatter = DateFormatter()
        formatter.dateFormat = "yyyy-MM-dd HH:mm"
        formatter.timeZone = .gmt
        return formatter.date(from: string)!
    }

    @Test func offlineWins() {
        let now = utc("2026-10-28 12:00")
        #expect(LiveStatus.resolve(isOffline: true, hasVehicles: true, firstTickAt: now, now: now) == .offline)
    }

    @Test func loadingUntilFirstTick() {
        let night = utc("2026-10-28 23:00")
        #expect(LiveStatus.resolve(isOffline: false, hasVehicles: false, firstTickAt: nil, now: night) == .loading)
    }

    @Test func asleepOnlyOutsideServiceHours() {
        let night = utc("2026-10-28 23:00")
        let day = utc("2026-10-28 12:00")
        #expect(LiveStatus.resolve(isOffline: false, hasVehicles: false, firstTickAt: night, now: night) == .asleep)
        #expect(LiveStatus.resolve(isOffline: false, hasVehicles: true, firstTickAt: night, now: night) == .running)
        #expect(LiveStatus.resolve(isOffline: false, hasVehicles: false, firstTickAt: day, now: day) == .loading)
    }

    @Test func emptyDayMapStopsLoadingAfterGrace() {
        let tick = utc("2026-10-28 12:00")
        let later = tick.addingTimeInterval(LiveStatus.loadingGrace + 1)
        #expect(LiveStatus.resolve(isOffline: false, hasVehicles: false, firstTickAt: tick, now: later) == .running)
    }

    @Test func serviceHoursRunFromHalfFourToHalfPastMidnightInCluj() {
        // EET, UTC+2: 04:30 in Cluj is 02:30 UTC, 00:30 the night after is 22:30 UTC
        #expect(!LiveStatus.isServiceHours(utc("2026-10-28 02:29")))
        #expect(LiveStatus.isServiceHours(utc("2026-10-28 02:30")))
        #expect(LiveStatus.isServiceHours(utc("2026-10-28 21:59"))) // 23:59 in Cluj
        #expect(LiveStatus.isServiceHours(utc("2026-10-28 22:29"))) // 00:29, past midnight
        #expect(!LiveStatus.isServiceHours(utc("2026-10-28 22:30")))
        // EEST, UTC+3: the same Cluj hours an hour earlier in UTC
        #expect(!LiveStatus.isServiceHours(utc("2026-07-28 01:29")))
        #expect(LiveStatus.isServiceHours(utc("2026-07-28 01:30")))
        #expect(LiveStatus.isServiceHours(utc("2026-07-28 21:29")))
        #expect(!LiveStatus.isServiceHours(utc("2026-07-28 21:30")))
    }

    private func row() -> PlainSchedule {
        PlainSchedule(local: LocalSchedule(
            routeShortName: "25",
            serviceDay: "lv",
            routeLongName: "",
            serviceName: "",
            serviceStart: "",
            inStopName: "",
            outStopName: "",
            inDepartures: ["00:20", "05:40", "06:10"],
            outDepartures: ["05:12", "23:30"],
            cachedAt: .now
        ))
    }

    /// 2026-12-01 in Cluj.
    private func cluj(_ day: Int, _ hour: Int, _ minute: Int) -> Date {
        CityClock.calendar.date(from: DateComponents(year: 2026, month: 12, day: day, hour: hour, minute: minute))!
    }

    @Test func firstDepartureSkipsLateRunsAndPast() {
        let today = cluj(1, 0, 0)
        let tomorrow = cluj(2, 0, 0)
        #expect(LiveStatus.firstDeparture(in: [row()], morning: tomorrow, now: cluj(1, 23, 0))?.text == "05:12")
        #expect(LiveStatus.firstDeparture(in: [row()], morning: today, now: cluj(1, 5, 30))?.text == "05:40")
    }

    @Test func pastMidnightTheNextMorningIsTheComingOne() {
        for now in [cluj(2, 0, 0), cluj(2, 1, 30), cluj(2, 2, 59)] {
            let morning = CityClock.calendar.startOfDay(for: LiveStatus.nextServiceMorning(after: now))
            #expect(morning == cluj(2, 0, 0))
            // the 00:20 still to run belongs to the night before, not this morning
            #expect(LiveStatus.firstDeparture(in: [row()], morning: morning, now: now)?.text == "05:12")
        }
    }
}
