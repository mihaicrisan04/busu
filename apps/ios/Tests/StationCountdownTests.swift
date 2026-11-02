import Foundation
import Testing
@testable import Busu

struct StationCountdownTests {
    private let start = Date(timeIntervalSinceReferenceDate: 0)

    private func arrival(_ line: String, in minutes: Double) -> StationCountdown.Arrival {
        StationCountdown.Arrival(line: line, routeType: 3, arrival: start.addingTimeInterval(minutes * 60))
    }

    private func rows(_ arrivals: [StationCountdown.Arrival], after minutes: Double) -> [String] {
        StationCountdown.rows(arrivals, at: start.addingTimeInterval(minutes * 60)).map { "\($0.line) \($0.minutes)" }
    }

    @Test func showsTheNextBusOfEachLineSoonestFirst() {
        let arrivals = [arrival("35", in: 6), arrival("25", in: 2), arrival("25", in: 9), arrival("9", in: 4)]
        #expect(rows(arrivals, after: 0) == ["25 2", "9 4", "35 6"])
    }

    @Test func keepsThreeLines() {
        let arrivals = [arrival("1", in: 1), arrival("2", in: 2), arrival("3", in: 3), arrival("4", in: 4)]
        #expect(rows(arrivals, after: 0) == ["1 1", "2 2", "3 3"])
    }

    @Test func countsDownThenDropsAnArrivedBusForTheLinesNext() {
        let arrivals = [arrival("25", in: 2), arrival("25", in: 9)]
        #expect(rows(arrivals, after: 1) == ["25 1"])
        #expect(rows(arrivals, after: 2) == ["25 0"])
        #expect(rows(arrivals, after: 3) == ["25 6"])
    }

    @Test func entriesRunOneMinuteApartUntilTheLastBusLeaves() {
        let dates = StationCountdown.entryDates([arrival("25", in: 3)], from: start)
        #expect(dates.count == 5)
        #expect(dates[1].timeIntervalSince(dates[0]) == 60)
        #expect(StationCountdown.rows([arrival("25", in: 3)], at: dates.last!).isEmpty)
    }

    @Test func noArrivalsIsOneEmptyEntry() {
        #expect(StationCountdown.entryDates([], from: start) == [start])
    }

    @Test func followedBusIsDueOnceItsMinutesRoundToZero() {
        let state = FollowAttributes.ContentState(arrival: start.addingTimeInterval(150), atStation: false)
        #expect(state.minutes(at: start) == 3)
        #expect(state.minutes(at: state.dueDate.addingTimeInterval(-1)) == 1)
        #expect(state.minutes(at: state.dueDate.addingTimeInterval(1)) == 0)
    }
}
