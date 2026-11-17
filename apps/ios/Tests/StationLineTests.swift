import Foundation
import Testing
@testable import Busu

struct StationLineTests {
    private let now = Date(timeIntervalSince1970: 1_800_000_000)

    private func bus(
        _ vehicleId: String, trip: String, eta: Int, seenMinutesAgo seen: Double = 0, headsign: String = "Str. Unirii"
    ) -> StopArrival {
        let routeId = Int(trip.prefix { $0 != "_" }) ?? 25
        return StopArrival(
            vehicleId: vehicleId, label: nil, routeId: routeId, routeShortName: "\(routeId)", routeType: 3,
            routeColor: nil, tripId: trip, headsign: headsign, etaMinutes: eta, stopsAway: 1,
            positionAt: (now.timeIntervalSince1970 - seen * 60) * 1000
        )
    }

    /// The list as it landed at `now`, read `minutes` later.
    private func merge(
        live: [StopArrival], timetable: [StopPass] = [], after minutes: Double = 0, starred: Set<Int> = []
    ) -> [StationLine] {
        StationLine.merge(
            live: live, receivedAt: now, timetable: timetable, now: now.addingTimeInterval(minutes * 60), starred: starred
        )
    }

    /// A pass of `trip`, `{routeId}_{directionId}` as in Cluj.
    private func pass(trip: String, inMinutes minutes: Double, exact: Bool = false) -> StopPass {
        let ids = trip.split(separator: "_").compactMap { Int($0) }
        return StopPass(
            routeId: ids[0], routeShortName: "\(ids[0])", routeType: 3, tripId: trip, directionId: ids[1],
            headsign: "Zorilor", at: (now.timeIntervalSince1970 + minutes * 60) * 1000, exact: exact
        )
    }

    private func at(_ minutes: Double) -> Date {
        now.addingTimeInterval(minutes * 60)
    }

    @Test func groupsBusesPerLineAndDirection() {
        let lines = merge(
            live: [bus("b", trip: "25_0", eta: 9), bus("a", trip: "25_0", eta: 3), bus("c", trip: "25_1", eta: 5)]
        )
        #expect(lines.map(\.id) == ["25_0", "25_1"])
        #expect(lines[0].arrival?.vehicleId == "a")
        #expect(lines[0].later == [.init(at: at(9), approximate: false)])
        #expect(lines[1].later.isEmpty)
    }

    @Test func aLiveBusHidesItsScheduledPass() {
        let lines = merge(
            live: [bus("a", trip: "25_0", eta: 12)],
            timetable: [pass(trip: "25_0", inMinutes: 2), pass(trip: "35_0", inMinutes: 4)]
        )
        #expect(lines.map(\.id) == ["25_0", "35_0"])
        #expect(lines[0].when == .minutes(12))
        #expect(lines[1].when == .scheduled(at(4), exact: false))
    }

    /// The order itself is `StationCountdown`'s (`StationCountdownTests`);
    /// here a starred route id lifts its trips.
    @Test func starredRouteIdsLead() {
        let lines = merge(
            live: [bus("a", trip: "9_0", eta: 3), bus("b", trip: "42_0", eta: 12)],
            timetable: [pass(trip: "30_0", inMinutes: 1), pass(trip: "35_1", inMinutes: 6)],
            starred: [42, 35]
        )
        #expect(lines.map(\.id) == ["42_0", "35_1", "9_0", "30_0"])
        #expect(lines.map(\.routeId) == [42, 35, 9, 30])
    }

    @Test func theDaysPassesTakeTheirLineIdsFromTheNextPass() {
        let next = [pass(trip: "30_1", inMinutes: 4)]
        let day = [
            StationFeed.DayRow(
                routeShortName: "30", routeType: 3, directionId: 1, headsign: "Zorilor",
                passes: [at(4), at(19)].map { $0.timeIntervalSince1970 * 1000 }, exact: true
            ),
            StationFeed.DayRow(routeShortName: "30", routeType: 3, directionId: 0, headsign: "Gară", passes: [0], exact: true)
        ]
        let passes = StopPass.day(day, next: next)
        #expect(passes.map(\.tripId) == ["30_1", "30_1"])
        #expect(passes.map(\.date) == [at(4), at(19)])
        #expect(passes.map(\.exact) == [true, true])
        #expect(StopPass.day([], next: next) == next)
    }

    @Test func destinationsAreTheMostServedAtMostThreeInTheFeedsCasing() {
        let lines = merge(live: [
            bus("a", trip: "25_0", eta: 1, headsign: "Disp. Clăbucet"),
            bus("b", trip: "24_0", eta: 2, headsign: "VIVO"),
            bus("g", trip: "24_1", eta: 7, headsign: "VIVO"),
            bus("c", trip: "9_0", eta: 3, headsign: "Disp. Bucium"),
            bus("d", trip: "1_0", eta: 4, headsign: "Disp. Bucium"),
            bus("e", trip: "6_0", eta: 5, headsign: "Disp. Clăbucet"),
            bus("f", trip: "30_0", eta: 6, headsign: "Disp. Grigorescu")
        ])
        #expect(StationLine.destinations(lines) == ["Clăbucet", "VIVO", "Bucium"])
        #expect(StationLine.destinations([]).isEmpty)
        #expect(StationLine.destinationsText([]) == nil)
    }

    @Test func aPassIsApproximateUnlessTheBackendSaysItIsExact() throws {
        let json = """
        [{"routeId":35,"routeShortName":"35","routeType":3,"tripId":"35_0","directionId":0,"headsign":"Zorilor",
          "time":"08:41","at":1800000000000,"exact":true},
         {"routeId":35,"routeShortName":"35","routeType":3,"tripId":"35_1","directionId":1,"headsign":"Gară",
          "time":"08:47","at":1800000360000}]
        """
        let passes = try JSONDecoder().decode([StopPass].self, from: Data(json.utf8))
        #expect(passes.map(\.exact) == [true, false])
    }

    @Test func aFreshBusCountsDownFromWhenTheListLanded() {
        let lines = merge(live: [bus("a", trip: "25_0", eta: 6)], after: 1)
        #expect(lines[0].when == .minutes(5))
        #expect(lines[0].minutesAway == 5)
    }

    @Test func decodesWhenTheBusWasSeen() throws {
        let json = """
        [{"vehicleId":"v1","routeId":25,"routeShortName":"25","routeType":3,"tripId":"25_0","headsign":"Str. Unirii",
          "etaMinutes":4,"stopsAway":2,"positionAt":1800000000000,"etaSource":"learned"}]
        """
        let arrivals = try JSONDecoder().decode([StopArrival].self, from: Data(json.utf8))
        #expect(arrivals[0].countdown(receivedAt: now).seenAt == now)
    }
}
