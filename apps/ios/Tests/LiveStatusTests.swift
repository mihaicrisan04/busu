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

    @Test func serviceHourEdges() {
        #expect(!LiveStatus.isServiceHours(utc("2026-10-28 02:59")))
        #expect(LiveStatus.isServiceHours(utc("2026-10-28 03:00")))
        #expect(LiveStatus.isServiceHours(utc("2026-10-28 19:59")))
        #expect(!LiveStatus.isServiceHours(utc("2026-10-28 20:00")))
    }

    @Test func firstDepartureSkipsLateRunsAndPast() throws {
        let row = PlainSchedule(local: LocalSchedule(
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
        let calendar = Calendar.current
        let today = calendar.startOfDay(for: .now)
        let tomorrow = try #require(calendar.date(byAdding: .day, value: 1, to: today))
        let lateEvening = try #require(calendar.date(byAdding: .hour, value: 23, to: today))
        let halfFive = try #require(calendar.date(byAdding: .minute, value: 5 * 60 + 30, to: today))
        #expect(LiveStatus.firstDeparture(in: [row], morning: tomorrow, now: lateEvening)?.text == "05:12")
        #expect(LiveStatus.firstDeparture(in: [row], morning: today, now: halfFive)?.text == "05:40")
    }
}
