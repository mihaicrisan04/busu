@testable import Busu
import Foundation
import Testing

struct ServiceClockTests {
    private let calendar: Calendar = {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = TimeZone(identifier: "Europe/Bucharest")!
        return calendar
    }()

    /// 2026-11-30 is a Monday, 2026-12-05 a Saturday, 2026-12-06 a Sunday.
    private func date(_ day: Int, _ hour: Int, _ minute: Int, month: Int = 11) -> Date {
        calendar.date(from: DateComponents(year: 2026, month: month, day: day, hour: hour, minute: minute))!
    }

    /// Line 25N from its terminal: weekday nights only.
    private let night = WidgetTimetable.Terminal(name: "P-ța Mihai Viteazu", departures: [
        "lv": ["23:00", "23:30", "00:05", "00:35", "01:10"],
        "s": [],
        "d": []
    ])

    @Test func nightRunsFollowTheEveningOnes() {
        let departures = ["23:00", "23:30", "00:05", "00:35", "01:10"].departures
        #expect(departures.map(\.text) == ["23:00", "23:30", "00:05", "00:35", "01:10"])
        #expect(Set(departures.map(\.id)).count == 5)
    }

    @Test func aDayLinesLastRunAfterMidnightComesLast() {
        let departures = ["05:00", "12:00", "23:40", "00:10"].departures
        #expect(departures.map(\.text) == ["05:00", "12:00", "23:40", "00:10"])
    }

    @Test func pastMidnightSaturdayTheBoardStillShowsFridayNightsRuns() {
        let board = DepartureBoard(terminal: night, at: date(5, 0, 20, month: 12), rows: 3, calendar: calendar)
        #expect(board.departed?.text == "00:05")
        #expect(board.upcoming.map(\.text) == ["00:35", "01:10"])
    }

    @Test func pastMidnightOnTuesdayItIsStillMondaysServiceDay() {
        let clock = ServiceClock(date(1, 0, 20, month: 12), calendar: calendar)
        #expect(clock.day == .weekday)
        #expect(clock.minute == 24 * 60 + 20)
        #expect(clock.start == date(30, 0, 0))
    }

    @Test func pastMidnightOnSundayItIsStillSaturdaysServiceDay() {
        let clock = ServiceClock(date(6, 0, 20, month: 12), calendar: calendar)
        #expect(clock.day == .saturday)
        #expect(clock.minute == 1460)
    }

    @Test func pastMidnightOnMondayItIsStillSundaysServiceDay() {
        #expect(ServiceClock(date(30, 2, 59), calendar: calendar).day == .sunday)
    }

    @Test func theNewServiceDayStartsAtThree() {
        let lastMinute = ServiceClock(date(1, 2, 59, month: 12), calendar: calendar)
        #expect(lastMinute.day == .weekday && lastMinute.minute == 1619)
        let first = ServiceClock(date(1, 3, 0, month: 12), calendar: calendar)
        #expect(first.day == .weekday && first.minute == 180)
        #expect(first.start == date(1, 0, 0, month: 12))
        let saturday = ServiceClock(date(5, 3, 0, month: 12), calendar: calendar)
        #expect(saturday.day == .saturday)
    }

    @Test func aServiceMinuteMapsBackToTheNightAfter() {
        let clock = ServiceClock(date(30, 23, 0), calendar: calendar)
        #expect(clock.date(at: 24 * 60 + 35, calendar: calendar) == date(1, 0, 35, month: 12))
        #expect(clock.next(calendar: calendar).start == date(1, 0, 0, month: 12))
    }

    @Test func theNextDepartureCrossesMidnight() throws {
        let departures = ["05:00", "23:00", "23:30", "00:05", "00:35", "01:10"].departures
        let direction = DirectionSchedule(directionId: 0, boardStop: "", destination: "", departures: departures)
        let lateEvening = ServiceClock(date(30, 23, 45), calendar: calendar)
        #expect(direction.next(after: lateEvening.minute)?.text == "00:05")
        let pastMidnight = ServiceClock(date(1, 0, 20, month: 12), calendar: calendar)
        #expect(direction.next(after: pastMidnight.minute)?.text == "00:35")
        let index = try #require(TimetableAnchor.nextIndex(in: departures, now: pastMidnight.minute))
        #expect(departures[index].text == "00:35")
        let afterLastRun = ServiceClock(date(1, 1, 20, month: 12), calendar: calendar)
        #expect(TimetableAnchor.nextIndex(in: departures, now: afterLastRun.minute) == nil)
    }

    @Test func theBoardWaitsForThreeBeforeTheNextServiceDay() {
        let afterLastRun = DepartureBoard(terminal: night, at: date(1, 1, 30, month: 12), rows: 3, calendar: calendar)
        #expect(afterLastRun.departed?.text == "01:10")
        #expect(afterLastRun.upcoming.map(\.text) == ["23:00", "23:30"])
        let changes = DepartureBoard.changes(
            for: night, from: date(30, 23, 50), to: date(1, 3, 0, month: 12), calendar: calendar
        )
        #expect(changes == [
            date(1, 0, 6, month: 12), date(1, 0, 36, month: 12), date(1, 1, 11, month: 12), date(1, 3, 0, month: 12)
        ])
    }

    @Test func clockHoursWrapAfterTwentyThree() {
        let departures = ["23:30", "00:05", "01:10"].departures
        #expect(departures.map(\.minute) == [30, 5, 10])
        #expect(Departure.clock(25 * 60 + 10) == "01:10")
        let rail = RailRange(minutes: departures.map(\.serviceMinute))
        #expect(rail.startHour == 20 && rail.endHour == 26)
        #expect(rail.labelHours(every: 3).map { $0 % 24 } == [21, 0])
    }

    @Test func theBoardTurnsToSaturdayAtThree() {
        let terminal = WidgetTimetable.Terminal(name: "Disp. Unirii", departures: [
            "lv": ["23:00", "01:10"],
            "s": ["06:00", "06:30"],
            "d": []
        ])
        let fridayNight = DepartureBoard(terminal: terminal, at: date(5, 2, 59, month: 12), rows: 3, calendar: calendar)
        #expect(fridayNight.departed?.text == "01:10")
        #expect(fridayNight.upcoming.map(\.text) == ["06:00", "06:30"])
        let saturday = DepartureBoard(terminal: terminal, at: date(5, 3, 0, month: 12), rows: 3, calendar: calendar)
        #expect(saturday.departed == nil)
        #expect(saturday.upcoming.map(\.text) == ["06:00", "06:30"])
        let changes = DepartureBoard.changes(
            for: terminal, from: date(5, 2, 59, month: 12), to: date(5, 3, 0, month: 12), calendar: calendar
        )
        #expect(changes == [date(5, 3, 0, month: 12)])
    }
}

/// Changes the process time zone, so its tests run one at a time.
@Suite(.serialized)
struct ServiceClockTimeZoneTests {
    @Test func aPhoneOutsideClujReadsClujsServiceDay() throws {
        let deviceZone = NSTimeZone.default
        NSTimeZone.default = try #require(TimeZone(identifier: "America/New_York"))
        defer { NSTimeZone.default = deviceZone }
        #expect(Calendar.current.timeZone.identifier == "America/New_York")
        // Tuesday 22:20Z in winter is 00:20 Wednesday in Cluj, 17:20 Tuesday in New York
        let date = try #require(ISO8601DateFormatter().date(from: "2026-12-01T22:20:00Z"))
        let clock = ServiceClock(date)
        #expect(clock.day == .weekday)
        #expect(clock.minute == 24 * 60 + 20)
        #expect(clock.start == CityClock.calendar.date(from: DateComponents(year: 2026, month: 12, day: 1)))
        let saturdayNight = try #require(ISO8601DateFormatter().date(from: "2026-12-05T22:20:00Z"))
        #expect(ServiceClock(saturdayNight).day == .saturday)
        #expect(ServiceClock(saturdayNight).minute == 1460)
    }
}
