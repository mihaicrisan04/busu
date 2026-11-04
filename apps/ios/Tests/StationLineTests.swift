import Foundation
import Testing
@testable import Busu

struct StationLineTests {
    private let now = Date(timeIntervalSince1970: 1_800_000_000)

    private func bus(_ vehicleId: String, trip: String, eta: Int, seenMinutesAgo seen: Double = 0) -> StopArrival {
        StopArrival(
            vehicleId: vehicleId, label: nil, routeId: 25, routeShortName: "25", routeType: 3,
            routeColor: nil, tripId: trip, headsign: "Str. Unirii", etaMinutes: eta, stopsAway: 1,
            positionAt: (now.timeIntervalSince1970 - seen * 60) * 1000
        )
    }

    /// The list as it landed at `now`, read `minutes` later.
    private func merge(live: [StopArrival], timetable: [StopPass] = [], after minutes: Double = 0) -> [StationLine] {
        StationLine.merge(live: live, receivedAt: now, timetable: timetable, now: now.addingTimeInterval(minutes * 60))
    }

    private func pass(trip: String, inMinutes minutes: Double, line: String = "35") -> StopPass {
        StopPass(
            routeId: 35, routeShortName: line, routeType: 3, routeColor: nil, tripId: trip,
            directionId: 0, headsign: "Zorilor", time: "08:41",
            at: (now.timeIntervalSince1970 + minutes * 60) * 1000, exact: false
        )
    }

    @Test func groupsBusesPerLineAndDirection() {
        let lines = merge(
            live: [bus("b", trip: "25_0", eta: 9), bus("a", trip: "25_0", eta: 3), bus("c", trip: "25_1", eta: 5)]
        )
        #expect(lines.map(\.id) == ["25_0", "25_1"])
        #expect(lines[0].arrival?.vehicleId == "a")
        #expect(lines[0].following?.vehicleId == "b")
        #expect(lines[1].following == nil)
    }

    @Test func aLiveBusHidesItsScheduledPass() {
        let lines = merge(
            live: [bus("a", trip: "25_0", eta: 12)],
            timetable: [pass(trip: "25_0", inMinutes: 2), pass(trip: "35_0", inMinutes: 4)]
        )
        #expect(lines.map(\.id) == ["35_0", "25_0"])
        #expect(lines[0].when == .scheduled(now.addingTimeInterval(4 * 60), exact: false))
        #expect(lines[1].when == .minutes(12))
    }

    @Test func dropsPassesThatAlreadyWentBy() {
        let lines = merge(live: [], timetable: [pass(trip: "35_0", inMinutes: -2)])
        #expect(lines.isEmpty)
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

    @Test func aBusSeenOverTwoMinutesAgoReadsAsAboutItsClockTimeWithoutNewData() {
        let live = [bus("a", trip: "25_0", eta: 8)]
        #expect(merge(live: live, after: 2)[0].when == .minutes(6))
        let aging = merge(live: live, after: 2.1)[0]
        #expect(aging.when == .estimated(now.addingTimeInterval(8 * 60)))
        #expect(aging.when.isApproximate)
        #expect(aging.minutesAway == 6)
    }

    @Test func theBusAfterAgesOnItsOwn() {
        let lines = merge(live: [bus("a", trip: "25_0", eta: 3), bus("b", trip: "25_0", eta: 9, seenMinutesAgo: 3)])
        #expect(lines[0].when == .minutes(3))
        #expect(lines[0].followingWhen == .estimated(now.addingTimeInterval(9 * 60)))
    }

    @Test func aBusTooOldToTrustFallsBackOnTheTimetable() {
        let lines = merge(
            live: [bus("a", trip: "25_0", eta: 14)],
            timetable: [pass(trip: "25_0", inMinutes: 12)],
            after: 10.1
        )
        #expect(lines.count == 1)
        #expect(lines[0].arrival == nil)
        #expect(lines[0].when == .scheduled(now.addingTimeInterval(12 * 60), exact: false))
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
