import Foundation
import Testing
@testable import Busu

struct StationLineTests {
    private let now = Date(timeIntervalSince1970: 1_800_000_000)

    private func bus(_ vehicleId: String, trip: String, eta: Int) -> StopArrival {
        StopArrival(
            vehicleId: vehicleId, label: nil, routeId: 25, routeShortName: "25", routeType: 3,
            routeColor: nil, tripId: trip, headsign: "Str. Unirii", etaMinutes: eta, stopsAway: 1
        )
    }

    private func pass(trip: String, inMinutes minutes: Double, line: String = "35") -> StopPass {
        StopPass(
            routeId: 35, routeShortName: line, routeType: 3, routeColor: nil, tripId: trip,
            directionId: 0, headsign: "Zorilor", time: "08:41",
            at: (now.timeIntervalSince1970 + minutes * 60) * 1000, exact: false
        )
    }

    @Test func groupsBusesPerLineAndDirection() {
        let lines = StationLine.merge(
            live: [bus("b", trip: "25_0", eta: 9), bus("a", trip: "25_0", eta: 3), bus("c", trip: "25_1", eta: 5)],
            timetable: [],
            now: now
        )
        #expect(lines.map(\.id) == ["25_0", "25_1"])
        #expect(lines[0].arrival?.vehicleId == "a")
        #expect(lines[0].following?.vehicleId == "b")
        #expect(lines[1].following == nil)
    }

    @Test func aLiveBusHidesItsScheduledPass() {
        let lines = StationLine.merge(
            live: [bus("a", trip: "25_0", eta: 12)],
            timetable: [pass(trip: "25_0", inMinutes: 2), pass(trip: "35_0", inMinutes: 4)],
            now: now
        )
        #expect(lines.map(\.id) == ["35_0", "25_0"])
        #expect(lines[0].scheduled != nil)
        #expect(lines[1].scheduled == nil)
    }

    @Test func dropsPassesThatAlreadyWentBy() {
        let lines = StationLine.merge(live: [], timetable: [pass(trip: "35_0", inMinutes: -2)], now: now)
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
}
