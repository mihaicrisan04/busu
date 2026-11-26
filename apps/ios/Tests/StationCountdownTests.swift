import Foundation
import Testing
@testable import Busu

/// The station widget's honest overlay. Android runs the same cases
/// (`StationBoardTest.kt`).
struct StationCountdownTests {
    private let start = Date(timeIntervalSinceReferenceDate: 0)

    private func at(_ minutes: Double) -> Date {
        start.addingTimeInterval(minutes * 60)
    }

    private func live(_ line: String, in minutes: Double, seenAt seen: Double = 0) -> StationCountdown.Arrival {
        StationCountdown.Arrival(line: line, routeType: 3, arrival: at(minutes), seenAt: at(seen))
    }

    private func pass(_ line: String, at minutes: Double, exact: Bool = false) -> StationCountdown.Pass {
        StationCountdown.Pass(line: line, routeType: 3, at: at(minutes), exact: exact)
    }

    private func rows(
        live: [StationCountdown.Arrival] = [],
        scheduled: [StationCountdown.Pass] = [],
        after minutes: Double
    ) -> [String] {
        StationCountdown.rows(live: live, scheduled: scheduled, at: at(minutes)).map { row in
            switch row.when {
            case let .minutes(minutes): "\(row.line) \(minutes) min"
            case let .countdown(date): "\(row.line) ↓\(Int(date.timeIntervalSince(start) / 60))"
            case let .estimated(date): "\(row.line) ~\(Int(date.timeIntervalSince(start) / 60))"
            case let .scheduled(date, exact): "\(row.line) \(exact ? "" : "~")@\(Int(date.timeIntervalSince(start) / 60))"
            }
        }
    }

    @Test func freshLiveBusesCountDownSoonestFirst() {
        let buses = [live("35", in: 6), live("25", in: 2), live("25", in: 9), live("9", in: 4)]
        #expect(rows(live: buses, after: 0) == ["25 2 min", "9 4 min", "35 6 min"])
    }

    @Test func keepsThreeLines() {
        let buses = [live("1", in: 1), live("2", in: 2), live("3", in: 3), live("4", in: 4)]
        #expect(rows(live: buses, after: 0) == ["1 1 min", "2 2 min", "3 3 min"])
    }

    @Test func minutesShowOnlyWhileTheFetchIsAtMostTwoMinutesOld() {
        let buses = [live("25", in: 8)]
        #expect(rows(live: buses, after: 2) == ["25 6 min"])
        #expect(rows(live: buses, after: 2.1) == ["25 ~8"])
    }

    @Test func agingLiveShowsItsEstimatedClockTimeUntilTenMinutes() {
        let buses = [live("25", in: 14)]
        #expect(rows(live: buses, after: 5) == ["25 ~14"])
        #expect(rows(live: buses, after: 10) == ["25 ~14"])
    }

    @Test func liveOlderThanTenMinutesFallsBackOnTheTimetable() {
        let buses = [live("25", in: 14)]
        let timetable = [pass("25", at: 12), pass("25", at: 24)]
        #expect(rows(live: buses, scheduled: timetable, after: 10.1) == ["25 ~@12"])
        #expect(rows(live: buses, after: 10.1).isEmpty)
    }

    @Test func aBusWhoseEstimatedTimeHasPassedDrops() {
        let buses = [live("25", in: 4), live("25", in: 9)]
        #expect(rows(live: buses, after: 1) == ["25 3 min"])
        #expect(rows(live: buses, after: 4) == ["25 ~4"])
        #expect(rows(live: buses, after: 5) == ["25 ~9"])
        #expect(rows(live: [live("25", in: 4)], scheduled: [pass("25", at: 20)], after: 5) == ["25 ~@20"])
    }

    @Test func ageCountsFromWhereTheBusWasSeenNotTheFetch() {
        let buses = [live("25", in: 6, seenAt: -1.5)]
        #expect(rows(live: buses, after: 0) == ["25 6 min"])
        #expect(rows(live: buses, after: 1) == ["25 ~6"])
    }

    @Test func aLiveBusWinsOverItsLinesTimetable() {
        let buses = [live("25", in: 7)]
        let timetable = [pass("25", at: 3), pass("35", at: 5)]
        #expect(rows(live: buses, scheduled: timetable, after: 0) == ["35 ~@5", "25 7 min"])
    }

    @Test func linesWithoutABusShowTheirNextScheduledPass() {
        let timetable = [pass("25", at: 3), pass("25", at: 13), pass("101", at: 8)]
        #expect(rows(scheduled: timetable, after: 0) == ["25 ~@3", "101 ~@8"])
        #expect(rows(scheduled: timetable, after: 4) == ["101 ~@8", "25 ~@13"])
    }

    @Test func aPassIsApproximateUnlessItIsTheLinesPublishedDeparture() {
        let timetable = [pass("25", at: 3), pass("101", at: 8, exact: true)]
        #expect(rows(scheduled: timetable, after: 0) == ["25 ~@3", "101 @8"])
    }

    @Test func onlyEstimatesAndPassesAwayFromTheFirstStopAreApproximate() {
        #expect(!StationCountdown.When.minutes(4).isApproximate)
        #expect(!StationCountdown.When.countdown(to: at(4)).isApproximate)
        #expect(StationCountdown.When.estimated(at(4)).isApproximate)
        #expect(StationCountdown.When.scheduled(at(4), exact: false).isApproximate)
        #expect(!StationCountdown.When.scheduled(at(4), exact: true).isApproximate)
    }

    @Test func aSingleBusFollowsTheSameLadderAsTheRows() {
        let bus = live("25", in: 8)
        #expect(StationCountdown.when(bus, at: at(2)) == .minutes(6))
        #expect(StationCountdown.when(bus, at: at(2), countsDown: true) == .countdown(to: at(8)))
        #expect(StationCountdown.when(bus, at: at(2.1)) == .estimated(at(8)))
        #expect(StationCountdown.when(bus, at: at(10.1)) == nil)
        #expect(StationCountdown.when(live("25", in: 4), at: at(5)) == nil)
    }

    @Test func entriesRunOneMinuteApartForTwoHours() {
        let dates = StationCountdown.entryDates(from: start)
        #expect(dates.count == 120)
        #expect(dates[1].timeIntervalSince(dates[0]) == 60)
    }

    @Test func clockTimesUseClujsTwentyFourHourClock() {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = CityClock.timeZone
        let evening = calendar.date(from: DateComponents(year: 2026, month: 11, day: 3, hour: 22, minute: 58))!
        #expect(CityClock.string(evening) == "22:58")
    }
}

/// The station widget's saved snapshot and what it decodes from the backend.
struct StationSnapshotTests {
    private let noon = Date(timeIntervalSince1970: 1_793_793_600) // 2026-11-04 12:00 UTC
    private var utc: Calendar {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = TimeZone(identifier: "UTC")!
        return calendar
    }

    private func snapshot(savedAt: Date?, lastPassIn hours: Double = 6) -> StationSnapshot {
        StationSnapshot(
            passes: [.init(line: "25", routeType: 3, at: noon.addingTimeInterval(hours * 3600), exact: false)],
            passesSavedAt: savedAt
        )
    }

    @Test func theDaysTimetableIsFetchedOncePerDay() {
        #expect(snapshot(savedAt: nil).needsTimetable(at: noon, calendar: utc))
        #expect(!snapshot(savedAt: noon.addingTimeInterval(-3 * 3600)).needsTimetable(at: noon, calendar: utc))
        #expect(snapshot(savedAt: noon.addingTimeInterval(-13 * 3600)).needsTimetable(at: noon, calendar: utc))
    }

    @Test func aTimetableWithNoPassLeftIsFetchedAgain() {
        let ranOut = snapshot(savedAt: noon.addingTimeInterval(-3600), lastPassIn: -1)
        #expect(ranOut.needsTimetable(at: noon, calendar: utc))
    }

    @Test func roundTripsThroughTheAppGroupFile() throws {
        let saved = StationSnapshot(
            passes: [.init(line: "25", routeType: 3, at: noon, exact: true)],
            passesSavedAt: noon,
            live: [.init(line: "35", routeType: 3, arrival: noon, seenAt: noon)],
            fetchedAt: noon
        )
        let data = try JSONEncoder().encode(saved)
        #expect(try JSONDecoder().decode(StationSnapshot.self, from: data) == saved)
    }

    @Test func liveRowsArriveTheirEtaAfterTheFetchAndAgeFromTheirPosition() throws {
        let json = """
        [{"routeShortName":"25","routeType":3,"etaMinutes":4,"positionAt":1793793540000,"etaSource":"learned","extra":1},
         {"routeShortName":"35","routeType":3,"etaMinutes":2,"positionAt":1793793660000}]
        """
        let rows = try JSONDecoder().decode([StationFeed.LiveRow].self, from: Data(json.utf8))
        let arrivals = rows.map { $0.arrival(fetchedAt: noon) }
        #expect(arrivals[0].seenAt == noon.addingTimeInterval(-60))
        #expect(arrivals[0].arrival == noon.addingTimeInterval(4 * 60))
        // a position stamped after the fetch (clock skew) counts as seen at the fetch
        #expect(arrivals[1].seenAt == noon)
        #expect(arrivals[1].arrival == noon.addingTimeInterval(2 * 60))
    }

    @Test func aFourMinuteEtaFromAMinuteOldPositionStillShowsFourMinutes() throws {
        let json = #"[{"routeShortName":"25","routeType":3,"etaMinutes":4,"positionAt":1793793540000}]"#
        let row = try JSONDecoder().decode([StationFeed.LiveRow].self, from: Data(json.utf8))[0]
        let arrival = row.arrival(fetchedAt: noon)
        #expect(StationCountdown.rows(live: [arrival], scheduled: [], at: noon).map(\.when) == [.minutes(4)])
    }

    /// Android: `theEtaCountsFromTheFetchAndThePositionOnlyAgesIt`.
    @Test func theEtaCountsFromTheFetchAndThePositionOnlyAgesIt() throws {
        let json = #"[{"routeShortName":"25","routeType":3,"etaMinutes":4,"positionAt":1793793510000}]"#
        let row = try JSONDecoder().decode([StationFeed.LiveRow].self, from: Data(json.utf8))[0]
        let arrival = row.arrival(fetchedAt: noon)
        #expect(arrival.arrival == noon.addingTimeInterval(4 * 60))
        #expect(arrival.seenAt == noon.addingTimeInterval(-90))
        let when = { (after: TimeInterval) in
            StationCountdown.rows(live: [arrival], scheduled: [], at: noon.addingTimeInterval(after)).map(\.when)
        }
        #expect(when(0) == [.minutes(4)])
        #expect(when(24) == [.minutes(4)])
        #expect(when(36) == [.estimated(arrival.arrival)])
    }

    @Test func dayRowsFlattenIntoPasses() throws {
        let json = """
        [{"routeShortName":"25","routeType":3,"directionId":0,"headsign":"Unirii","exact":true,"passes":[1793793600000,1793794200000]}]
        """
        let rows = try JSONDecoder().decode([StationFeed.DayRow].self, from: Data(json.utf8))
        #expect(rows.flatMap(\.stationPasses).map(\.at) == [noon, noon.addingTimeInterval(600)])
        #expect(rows.flatMap(\.stationPasses).map(\.exact) == [true, true])
    }

    @Test func aDayRowWithoutExactIsApproximate() throws {
        let json = #"[{"routeShortName":"25","routeType":3,"passes":[1793793600000]}]"#
        let rows = try JSONDecoder().decode([StationFeed.DayRow].self, from: Data(json.utf8))
        #expect(rows.flatMap(\.stationPasses).map(\.exact) == [false])
    }

    @Test func aSnapshotSavedBeforeExactStillDecodesAsApproximate() throws {
        let json = #"{"passes":[{"line":"25","routeType":3,"at":815400000}],"live":[]}"#
        let snapshot = try JSONDecoder().decode(StationSnapshot.self, from: Data(json.utf8))
        #expect(snapshot.passes.map(\.exact) == [false])
        #expect(snapshot.rows(at: Date(timeIntervalSinceReferenceDate: 815_399_700)).map(\.when) == [
            .scheduled(Date(timeIntervalSinceReferenceDate: 815_400_000), exact: false)
        ])
    }
}

/// The Live Activities' content as the backend pushes it.
struct LiveActivityContentTests {
    @Test func decodesTheStationPush() throws {
        let json = """
        {"rows":[{"line":"25","routeType":3,"arrivesAt":1793793780.5,"source":"live"},
                 {"line":"35","routeType":3,"arrivesAt":1793793960,"source":"estimated"},
                 {"line":"101","routeType":0,"arrivesAt":1793794200,"source":"scheduled"}],
         "updatedAt":1793793600}
        """
        let state = try JSONDecoder().decode(StationWatchAttributes.ContentState.self, from: Data(json.utf8))
        #expect(state.rows.map(\.line) == ["25", "35", "101"])
        #expect(state.rows[0].arrivesAt.date == Date(timeIntervalSince1970: 1_793_793_780.5))
        #expect(state.rows.map(\.source) == [.live, .estimated, .scheduled])
        let pushedAt = Date(timeIntervalSince1970: 1_793_793_600)
        #expect(state.board(at: pushedAt, isStale: false).map(\.when) == [
            .countdown(to: state.rows[0].arrivesAt.date),
            .estimated(Date(timeIntervalSince1970: 1_793_793_960)),
            .scheduled(Date(timeIntervalSince1970: 1_793_794_200), exact: false)
        ])
        let encoded = try JSONSerialization.jsonObject(with: JSONEncoder().encode(state)) as? [String: Any]
        #expect(encoded?["updatedAt"] as? Double == 1_793_793_600)
        #expect(state.staleDate == Date(timeIntervalSince1970: 1_793_793_780))
    }

    @Test func aStationPushSaysWhichPassIsThePublishedDeparture() throws {
        let json = """
        {"rows":[{"line":"101","routeType":0,"arrivesAt":1793794200,"source":"scheduled","exact":true},
                 {"line":"25","routeType":3,"arrivesAt":1793794500,"source":"scheduled","exact":false}],
         "updatedAt":1793793600}
        """
        let state = try JSONDecoder().decode(StationWatchAttributes.ContentState.self, from: Data(json.utf8))
        #expect(state.board(at: Date(timeIntervalSince1970: 1_793_793_600), isStale: false).map(\.when) == [
            .scheduled(Date(timeIntervalSince1970: 1_793_794_200), exact: true),
            .scheduled(Date(timeIntervalSince1970: 1_793_794_500), exact: false)
        ])
        let roundTripped = try JSONDecoder().decode(
            StationWatchAttributes.ContentState.self, from: JSONEncoder().encode(state)
        )
        #expect(roundTripped == state)
    }

    @Test func decodesTheBusPush() throws {
        let json = #"{"arrivesAt":1793794200,"atStation":false,"updatedAt":1793793600}"#
        let state = try JSONDecoder().decode(FollowAttributes.ContentState.self, from: Data(json.utf8))
        #expect(state.arrivesAt.date == Date(timeIntervalSince1970: 1_793_794_200))
        // nothing new for three minutes, well before the bus is due
        #expect(state.staleDate == Date(timeIntervalSince1970: 1_793_793_780))
    }

    @Test func aFollowedBusIsDueOnceItsMinutesRoundToZero() {
        let start = Date(timeIntervalSince1970: 1_793_793_600)
        let state = FollowAttributes.ContentState(
            arrivesAt: UnixTime(start.addingTimeInterval(150)), atStation: false, updatedAt: UnixTime(start)
        )
        #expect(state.minutes(at: start) == 3)
        #expect(state.minutes(at: state.dueDate.addingTimeInterval(-1)) == 1)
        #expect(state.minutes(at: state.dueDate.addingTimeInterval(1)) == 0)
        #expect(state.staleDate == state.dueDate)
    }

    @Test func aStationBoardNeverCountsAPassedBusBackUp() {
        let start = Date(timeIntervalSince1970: 1_793_793_600)
        let arrival = start.addingTimeInterval(4 * 60)
        let state = StationWatchAttributes.ContentState(rows: [
            .init(line: "25", routeType: 3, arrivesAt: UnixTime(arrival), source: .live),
            .init(line: "35", routeType: 3, arrivesAt: UnixTime(arrival), source: .estimated),
            .init(line: "101", routeType: 0, arrivesAt: UnixTime(arrival), source: .scheduled)
        ], updatedAt: UnixTime(start))
        let board = { (date: Date, isStale: Bool) in state.board(at: date, isStale: isStale).map(\.when) }
        #expect(board(start, false) == [.countdown(to: arrival), .estimated(arrival), .scheduled(arrival, exact: false)])
        #expect(board(arrival.addingTimeInterval(-29), false) == [.minutes(0), .estimated(arrival), .scheduled(arrival, exact: false)])
        #expect(board(arrival.addingTimeInterval(29), false) == [.minutes(0), .estimated(arrival), .scheduled(arrival, exact: false)])
        #expect(board(arrival.addingTimeInterval(31), false).isEmpty)
        #expect(board(start, true) == [.estimated(arrival), .estimated(arrival), .scheduled(arrival, exact: false)])
        #expect(board(arrival, true) == [.minutes(0), .estimated(arrival), .scheduled(arrival, exact: false)])
    }

    @Test func aFollowedBusReadsNowOnceDueWhateverTheStaleness() {
        let start = Date(timeIntervalSince1970: 1_793_793_600)
        let state = FollowAttributes.ContentState(
            arrivesAt: UnixTime(start.addingTimeInterval(240)), atStation: false, updatedAt: UnixTime(start)
        )
        #expect(state.when(at: start, isStale: false) == .countdown(to: state.arrivesAt.date))
        #expect(state.when(at: start, isStale: true) == .estimated(state.arrivesAt.date))
        #expect(state.when(at: state.dueDate, isStale: false) == .minutes(0))
        #expect(state.when(at: state.arrivesAt.date.addingTimeInterval(120), isStale: true) == .minutes(0))
    }

    @Test func aWatchedStationFollowsTheWidgetsFreshnessRules() {
        let now = Date(timeIntervalSince1970: 1_793_793_600)
        let live: [StationCountdown.Arrival] = [
            .init(line: "25", routeType: 3, arrival: now.addingTimeInterval(240), seenAt: now),
            .init(line: "35", routeType: 3, arrival: now.addingTimeInterval(360), seenAt: now.addingTimeInterval(-300)),
            .init(line: "9", routeType: 3, arrival: now.addingTimeInterval(420), seenAt: now.addingTimeInterval(-900))
        ]
        let scheduled = [StationCountdown.Pass(line: "9", routeType: 3, at: now.addingTimeInterval(600), exact: true)]
        let rows = StationCountdown.rows(live: live, scheduled: scheduled, at: now, countsDown: true)
        let state = StationWatchAttributes.ContentState(rows, at: now)
        #expect(state.rows.map(\.line) == ["25", "35", "9"])
        #expect(state.rows.map(\.source) == [.live, .estimated, .scheduled])
        #expect(state.rows.map(\.exact) == [false, false, true])
        #expect(state.rows.map(\.arrivesAt.date) == [240, 360, 600].map { now.addingTimeInterval($0) })
        #expect(state.updatedAt.date == now)
    }

    @Test func anAgingBusReadsAsAnEstimateOnTheLockScreen() throws {
        let now = Date(timeIntervalSince1970: 1_793_793_600)
        let arrival = now.addingTimeInterval(6 * 60)
        let aging = [StationCountdown.Arrival(line: "35", routeType: 3, arrival: arrival, seenAt: now.addingTimeInterval(-180))]
        let sent = StationWatchAttributes.ContentState(
            StationCountdown.rows(live: aging, scheduled: [], at: now, countsDown: true), at: now
        )
        let state = try JSONDecoder().decode(StationWatchAttributes.ContentState.self, from: JSONEncoder().encode(sent))
        #expect(state == sent)
        // `WhenText` draws an estimate as "~22:58", a pass as a plain "22:58"
        #expect(state.board(at: now, isStale: false).map(\.when) == [.estimated(arrival)])
    }

    @Test func stationLinksRoundTrip() {
        #expect(StationLink.stopId(in: StationLink.url(stopId: 123)) == 123)
        #expect(StationLink.stopId(in: URL(string: "https://busu-cluj.app/station/123")!) == nil)
    }
}
