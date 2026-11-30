@testable import Busu
import Foundation
import Testing

struct TimetableAnchorTests {
    private func times(_ raw: String...) -> [Departure] {
        raw.departures
    }

    private func minute(_ raw: String) -> Int {
        Departure(raw)?.serviceMinute ?? -1
    }

    // MARK: - Landing

    @Test func landsOnTheFirstDepartureAtOrAfterTheAnchor() {
        let day = times("09:40", "09:50", "10:04")
        #expect(TimetableAnchor.landingIndex(in: day, anchor: minute("09:44")) == 1)
        #expect(TimetableAnchor.landingIndex(in: day, anchor: minute("09:50")) == 1)
        #expect(TimetableAnchor.landingIndex(in: day, anchor: 0) == 0)
    }

    @Test func landsOnTheLastDepartureWhenTheAnchorIsPastTheEnd() {
        let day = times("05:10", "22:40")
        #expect(TimetableAnchor.landingIndex(in: day, anchor: minute("23:30")) == 1)
    }

    @Test func noLandingOnAnEmptyDay() {
        #expect(TimetableAnchor.landingIndex(in: [], anchor: 600) == nil)
    }

    @Test func todaysNextIsNilOnceTheLastBusLeft() {
        let day = times("05:10", "22:40")
        #expect(TimetableAnchor.nextIndex(in: day, now: minute("22:40")) == 1)
        #expect(TimetableAnchor.nextIndex(in: day, now: minute("22:41")) == nil)
    }

    @Test func aDrumFollowingNowRestsOnTodaysNextOrLandsWhereItWouldOnAnotherDay() {
        let today = times("09:39", "09:44", "09:49")
        let saturday = times("09:40", "09:50", "10:04")
        let now = minute("09:41")
        func following(_ departures: [Departure], isToday: Bool, now: Int, todayNext: Int?) -> Int? {
            TimetableAnchor.restingIndex(in: departures, anchor: nil, isToday: isToday, now: now, todayNext: todayNext)
        }
        #expect(following(today, isToday: true, now: now, todayNext: minute("09:44")) == 1)
        // another day keeps today's next departure, 09:44 → 09:50
        #expect(following(saturday, isToday: false, now: now, todayNext: minute("09:44")) == 1)
        // today is done: its last departure today, now elsewhere
        #expect(following(today, isToday: true, now: minute("23:00"), todayNext: nil) == 2)
        #expect(following(saturday, isToday: false, now: minute("23:00"), todayNext: nil) == 2)
        // only a day without departures shows the dash
        #expect(following([], isToday: true, now: now, todayNext: nil) == nil)
    }

    @Test func onceEveryDepartureLeftTheDrumRestsOnTheLastOneDimmed() throws {
        let night = times("23:00", "23:30", "00:05", "00:35", "01:10")
        let now = 25 * 60 + 21
        #expect(TimetableAnchor.nowIndex(in: night, now: now) == 4)
        #expect(TimetableAnchor.nowIndex(in: night, now: minute("00:20")) == 3)
        #expect(TimetableAnchor.nowIndex(in: [], now: now) == nil)
        let window = DayStrip.window(night, resting: 4, dimBefore: now)
        #expect(try window[0] == .departure(#require(Departure("00:35")), isPast: true))
        #expect(try window[1] == .departure(#require(Departure("01:10")), isPast: true))
        #expect(window[2] == nil)
    }

    @Test func anAnchoredDrumLandsOnItsAnchorEvenToday() {
        let today = times("09:39", "09:44", "18:15")
        let resting = TimetableAnchor.restingIndex(
            in: today, anchor: minute("18:00"), isToday: true, now: minute("09:41"), todayNext: minute("09:44")
        )
        #expect(resting == 2)
    }

    // MARK: - Day order and spin

    @Test func daysOrderMonFriSaturdaySunday() {
        #expect(ServiceDay.weekday < .saturday)
        #expect(ServiceDay.saturday < .sunday)
        #expect(ServiceDay.allCases.sorted() == [.weekday, .saturday, .sunday])
    }

    @Test func laterDaysSpinForwardEarlierBackwardWithoutWrapping() {
        #expect(DaySpin(from: .weekday, to: .saturday) == .forward)
        #expect(DaySpin(from: .saturday, to: .sunday) == .forward)
        #expect(DaySpin(from: .sunday, to: .weekday) == .backward)
        #expect(DaySpin(from: .saturday, to: .weekday) == .backward)
        #expect(DaySpin(from: .sunday, to: .sunday) == nil)
    }

    // MARK: - Rail

    /// Line 25 on dev: first bus 05:xx, last 22:xx, Mon–Fri busiest.
    private func line25() throws -> [PlainSchedule] {
        func row(_ day: String, _ inbound: [String], _ outbound: [String]) -> [String: Any] {
            [
                "_id": day, "routeShortName": "25", "serviceDay": day, "routeLongName": "",
                "serviceName": "", "serviceStart": "", "inStopName": "Disp. Clăbucet",
                "outStopName": "Snagov Nord", "inDepartures": inbound, "outDepartures": outbound
            ]
        }
        let rows = [
            row("lv", ["05:20", "09:44", "22:30"], ["05:35", "09:46", "22:45"]),
            row("s", ["05:50", "09:50"], ["06:00", "09:52", "22:10"]),
            row("d", ["06:20"], ["06:30", "21:55"])
        ]
        let data = try JSONSerialization.data(withJSONObject: rows)
        return try JSONDecoder().decode([PlainSchedule].self, from: data)
    }

    @Test func railSpansEveryDayAndBothDirections() throws {
        let index = try TimetableIndex(line25())
        #expect(index.rail == RailRange(startHour: 5, endHour: 23))
        #expect(index.runs(on: .sunday))
        let saturdayOut = index.departures(on: .saturday, direction: 1, fallingBack: false)
        #expect(saturdayOut.map(\.text) == ["06:00", "09:52", "22:10"])
    }

    @Test func railSpansAtLeastSixHours() {
        let short = RailRange(minutes: [minute("07:10"), minute("09:20")])
        #expect(short.startHour == 7 && short.endHour == 13)
        let late = RailRange(minutes: [minute("22:10"), minute("23:20")])
        #expect(late.startHour == 18 && late.endHour == 24)
    }

    @Test func minuteAndXRoundTrip() {
        let rail = RailRange(startHour: 5, endHour: 23)
        let width: CGFloat = 408
        #expect(rail.x(for: 5 * 60, width: width) == 0)
        #expect(rail.x(for: 23 * 60, width: width) == width)
        for minute in stride(from: 5 * 60, through: 23 * 60, by: 7) {
            #expect(rail.minute(at: rail.x(for: minute, width: width), width: width) == minute)
        }
        #expect(rail.minute(at: -40, width: width) == 5 * 60)
        #expect(rail.minute(at: 900, width: width) == 23 * 60)
    }

    @Test func labelsEveryThreeHoursInsideTheEnds() {
        let rail = RailRange(startHour: 5, endHour: 23)
        #expect(rail.labelHours(every: 3) == [6, 9, 12, 15, 18, 21])
        #expect(rail.labelHours(every: 6) == [6, 12, 18])
    }

    @Test func oneHapticPerHourCrossed() {
        #expect(TimetableAnchor.hourCrossings(from: minute("09:59"), to: minute("10:00")) == 1)
        #expect(TimetableAnchor.hourCrossings(from: minute("10:00"), to: minute("10:59")) == 0)
        #expect(TimetableAnchor.hourCrossings(from: minute("18:10"), to: minute("05:00")) == 13)
    }

    @Test func voiceOverStepsByWholeHours() {
        #expect(TimetableAnchor.wholeHour(from: minute("18:15"), step: 1) == minute("19:00"))
        #expect(TimetableAnchor.wholeHour(from: minute("18:15"), step: -1) == minute("18:00"))
        #expect(TimetableAnchor.wholeHour(from: minute("18:00"), step: -1) == minute("17:00"))
    }

    // MARK: - Strip

    private let weekday = DayStrip.window(
        ["09:39", "09:44", "09:49", "09:54", "09:59"].departures, resting: 1, dimBefore: nil
    )
    private let saturday = DayStrip.window(["09:40", "09:50", "10:04"].departures, resting: 1, dimBefore: nil)
    private let sunday = DayStrip.window(["09:55"].departures, resting: 0, dimBefore: nil)

    @Test func windowIsOneRowAboveTheRestingRowAndThreeBelow() throws {
        let window = DayStrip.window(["09:40", "09:50", "10:04"].departures, resting: 1, dimBefore: minute("09:45"))
        #expect(window.count == 5)
        #expect(try window[0] == .departure(#require(Departure("09:40")), isPast: true))
        #expect(try window[1] == .departure(#require(Departure("09:50")), isPast: false))
        #expect(window[3] == nil && window[4] == nil)
    }

    @Test func forwardStripPutsTheNewDayFiveRowsBelow() {
        var strip = DayStrip()
        strip.spin(.forward, from: weekday, drift: 0, to: saturday, drawn: 0)
        #expect(strip.target == 5)
        #expect(strip.groups.map(\.base) == [0, 5])
        let old = strip.groups[0]
        let new = strip.groups[1]
        #expect((0 ..< 5).map { old.slot(ofRow: $0, offset: 0) } == [0, 1, 2, 3, 4])
        #expect((0 ..< 5).map { new.slot(ofRow: $0, offset: 0) } == [5, 6, 7, 8, 9])
        #expect((0 ..< 5).map { new.slot(ofRow: $0, offset: 5) } == [0, 1, 2, 3, 4])
    }

    @Test func backwardStripPutsTheNewDayFiveRowsAbove() {
        var strip = DayStrip()
        strip.spin(.backward, from: saturday, drift: 0, to: weekday, drawn: 0)
        #expect(strip.target == -5)
        let new = strip.groups[1]
        #expect((0 ..< 5).map { new.slot(ofRow: $0, offset: 0) } == [-5, -4, -3, -2, -1])
    }

    @Test func oldRowsFadeOutAsNewRowsFadeInWithTheOffset() {
        var strip = DayStrip()
        strip.spin(.forward, from: weekday, drift: 0, to: saturday, drawn: 0)
        let old = strip.groups[0]
        let new = strip.groups[1]
        #expect(old.alpha(at: 0) == 1 && new.alpha(at: 0) == 0)
        #expect(old.alpha(at: 2.5) == 0.5 && new.alpha(at: 2.5) == 0.5)
        #expect(old.alpha(at: 5) == 0 && new.alpha(at: 5) == 1)
    }

    @Test func aFlickLeftMidRowStartsTheStripWhereTheRowsWere() {
        var strip = DayStrip()
        strip.spin(.forward, from: weekday, drift: 0.3, to: saturday, drawn: 0)
        #expect(strip.groups[0].slot(ofRow: 1, offset: 0) == 1 - 0.3)
        #expect(strip.groups[0].alpha(at: 0) == 1)
    }

    @Test func rapidTapsRetargetPastTheCurrentTarget() {
        var strip = DayStrip()
        strip.spin(.forward, from: weekday, drift: 0, to: saturday, drawn: 0)
        strip.spin(.forward, from: [], drift: 0, to: sunday, drawn: 2)
        #expect(strip.target == 10)
        #expect(strip.groups.map(\.base) == [0, 5, 10])
        #expect(strip.groups.last?.rows == sunday)
    }

    @Test func goingBackToTheSameDayReusesItsRows() {
        var strip = DayStrip()
        strip.spin(.forward, from: weekday, drift: 0, to: saturday, drawn: 0)
        strip.spin(.backward, from: [], drift: 0, to: weekday, drawn: 2)
        #expect(strip.target == 0)
        #expect(strip.groups.count == 2)
    }

    @Test func reversingJustAfterLandingPassesTheVisibleDayInsteadOfSwappingIt() {
        var strip = DayStrip()
        strip.spin(.forward, from: weekday, drift: 0, to: saturday, drawn: 0)
        strip.spin(.backward, from: [], drift: 0, to: sunday, drawn: 0.3)
        #expect(strip.target == -5)
        #expect(strip.groups.contains { $0.fadeCenter == 0 && $0.rows == weekday })
        #expect(strip.groups.contains { $0.fadeCenter == -5 && $0.rows == sunday })
    }

    @Test func aFaintDayAheadIsDroppedRatherThanPassedThrough() {
        var strip = DayStrip()
        strip.spin(.forward, from: weekday, drift: 0, to: saturday, drawn: 0)
        strip.spin(.backward, from: [], drift: 0, to: sunday, drawn: 4.9)
        #expect(!strip.groups.contains { $0.rows == weekday })
        #expect(abs(strip.target - -0.1) < 1e-9)
    }

    @Test func theStripNeverHoldsMoreThanFifteenRows() {
        var strip = DayStrip()
        strip.spin(.forward, from: weekday, drift: 0, to: saturday, drawn: 0)
        strip.spin(.forward, from: [], drift: 0, to: sunday, drawn: 1)
        strip.spin(.backward, from: [], drift: 0, to: saturday, drawn: 2)
        #expect(strip.groups.count == DayStrip.maxGroups)
        strip.spin(.forward, from: [], drift: 0, to: sunday, drawn: 0)
        #expect(strip.groups.count <= DayStrip.maxGroups)
        #expect(strip.groups.contains { $0.fadeCenter == strip.target && $0.rows == sunday })
    }

    @Test func aDashOrACrossfadeStaysInPlace() {
        var strip = DayStrip()
        strip.spin(.forward, from: weekday, drift: 0, to: DayStrip.dash, drawn: 0)
        #expect(strip.groups[1].slot(ofRow: 1, offset: 0) == 1)
        var calm = DayStrip()
        calm.spin(nil, from: weekday, drift: 0, to: saturday, drawn: 0)
        #expect(calm.groups.allSatisfy { !$0.moves })
        #expect(calm.target == 5)
    }

    @Test func settlingClearsTheStripButKeepsTheOffset() {
        var strip = DayStrip()
        strip.spin(.forward, from: weekday, drift: 0, to: saturday, drawn: 0)
        strip.settle()
        #expect(!strip.isSpinning)
        strip.spin(.forward, from: saturday, drift: 0, to: sunday, drawn: 0)
        #expect(strip.groups.map(\.base) == [5, 10])
    }

    // MARK: - Falloff and VoiceOver

    @Test func falloffMatchesTheBoard() {
        #expect(DrumFalloff.scale(0) == 1)
        #expect(abs(DrumFalloff.scale(-1) - 0.92) < 1e-9)
        #expect(abs(DrumFalloff.scale(3) - 0.76) < 1e-9)
        #expect(DrumFalloff.opacity(1) == 0.7)
        #expect(DrumFalloff.opacity(-2) == 0.45)
        #expect(DrumFalloff.opacity(3) == 0.22)
        #expect(DrumFalloff.opacity(7) == 0.22)
    }

    @Test func voiceOverReadsTheDayAndTime() {
        #expect(TimetableAnchor.spokenValue(day: .saturday, departure: Departure("09:50")) == "Saturday, 09:50")
        #expect(TimetableAnchor.spokenValue(day: .saturday, departure: nil) == "No more departures")
        #expect(
            TimetableAnchor.spokenValue(day: .saturday, departure: Departure("01:10"), dayIsDone: true)
                == "Saturday, 01:10, No more departures"
        )
    }
}
