import Foundation
import Testing
@testable import Busu

struct StationMatchingTests {
    private func stop(_ id: Int, _ name: String) -> PlainStop {
        PlainStop(_id: "\(id)", stopId: id, stopName: name, stopDesc: nil, stopLat: 0, stopLon: 0, locationType: nil, stopCode: nil)
    }

    private func line(_ id: Int, _ name: String) -> ConnectingRoute {
        ConnectingRoute(routeId: id, routeShortName: name, routeType: 3)
    }

    private var stops: [PlainStop] {
        [
            stop(1, "P-ța Cipariu Sud"),
            stop(2, "Piața Mihai Viteazul Est Sosire"),
            stop(3, "Mihai Eminescu"),
            stop(4, "Memorandumului Nord"),
            stop(5, "Ștefan cel Mare"),
            stop(6, "Bariera CFR Nord"),
            stop(7, "Barieră CFR Sud")
        ]
    }

    @Test(arguments: [
        ("cipa", [1]),
        ("CIPARIU", [1]),
        ("mihai", [3, 2]),
        ("stefan", [5]),
        ("ștefan", [5]),
        ("bariera", [6, 7]),
        ("mihai est", [2]),
        ("  ", []),
        ("xyz", [])
    ])
    func matchesIgnoringCaseAndDiacritics(query: String, expected: [Int]) {
        #expect(StationMatching.filter(stops, query: query).map(\.stopId) == expected)
    }

    @Test func foldsCommaAndCedillaVariants() {
        #expect(StationMatching.fold("Piața") == "piata")
        #expect(StationMatching.fold("Piaţa") == "piata")
        #expect(StationMatching.fold("Ştefan") == "stefan")
    }

    @Test func collapsesSameNamedStopsServingTheSameLines() {
        let twins = [stop(10, "VIVO"), stop(11, "Vivo")]
        let lines = [10: [line(1, "24B")], 11: [line(1, "24B")]]
        #expect(StationMatching.results(twins, lines: lines).map(\.id) == [10])
    }

    @Test func keepsSameNamedStopsServingDifferentLinesApart() {
        let twins = [stop(10, "Ploiești"), stop(11, "Ploiesti")]
        let lines = [10: [line(1, "10")], 11: [line(2, "52")]]
        #expect(StationMatching.results(twins, lines: lines).map(\.id) == [10, 11])
    }

    @Test func dropsStopsServingNoLineAndKeepsUnloadedOnes() {
        let lines = [1: [ConnectingRoute](), 2: [line(1, "25")]]
        let results = StationMatching.results([stop(1, "A"), stop(2, "B"), stop(3, "C")], lines: lines)
        #expect(results.map(\.id) == [2, 3])
    }

    @Test func sortsChipsInNaturalOrder() {
        let lines = [1: [line(3, "M26"), line(1, "25"), line(2, "9")]]
        let result = StationMatching.results([stop(1, "A")], lines: lines)
        #expect(result.first?.lines.map(\.routeShortName) == ["9", "25", "M26"])
    }
}

@MainActor
struct FavoriteStationsStoreTests {
    private let defaults: UserDefaults

    init() {
        let suite = "FavoriteStationsStoreTests-\(UUID().uuidString)"
        defaults = UserDefaults(suiteName: suite)!
        defaults.removePersistentDomain(forName: suite)
    }

    @Test func startsEmpty() {
        #expect(FavoriteStationsStore(defaults: defaults).stations.isEmpty)
    }

    @Test func togglesOnNewestFirstAndOff() {
        let store = FavoriteStationsStore(defaults: defaults)
        store.toggle(stopId: 1, name: "P-ța Cipariu Sud")
        store.toggle(stopId: 2, name: "Memorandumului Nord")
        #expect(store.stations.map(\.stopId) == [2, 1])
        #expect(store.isFavorite(1))

        store.toggle(stopId: 1, name: "P-ța Cipariu Sud")
        #expect(store.stations.map(\.stopId) == [2])
        #expect(!store.isFavorite(1))
    }

    @Test func persistsAcrossLaunches() {
        FavoriteStationsStore(defaults: defaults).toggle(stopId: 7, name: "Barieră CFR Sud")
        let reopened = FavoriteStationsStore(defaults: defaults)
        #expect(reopened.stations == [FavoriteStation(stopId: 7, name: "Barieră CFR Sud")])
    }
}

struct NextPerLineTests {
    private func arrival(_ vehicle: String, route: Int, headsign: String, eta: Int) -> StopArrival {
        StopArrival(
            vehicleId: vehicle,
            label: nil,
            routeId: route,
            routeShortName: "\(route)",
            routeType: 3,
            routeColor: nil,
            tripId: "t",
            headsign: headsign,
            etaMinutes: eta,
            stopsAway: 1
        )
    }

    @Test func keepsTheSoonestBusPerLineAndDirection() {
        let arrivals = [
            arrival("a", route: 25, headsign: "Bucium", eta: 2),
            arrival("b", route: 25, headsign: "Bucium", eta: 6),
            arrival("c", route: 25, headsign: "Unirii", eta: 4),
            arrival("d", route: 9, headsign: "Mănăștur", eta: 3),
            arrival("e", route: 30, headsign: "Gară", eta: 9)
        ]
        #expect(arrivals.nextPerLine(limit: 3).map(\.vehicleId) == ["a", "d", "c"])
    }

    @Test func sortsByEtaWhateverTheFeedOrder() {
        let arrivals = [
            arrival("late", route: 1, headsign: "X", eta: 8),
            arrival("soon", route: 2, headsign: "Y", eta: 1)
        ]
        #expect(arrivals.nextPerLine(limit: 3).map(\.vehicleId) == ["soon", "late"])
    }
}
