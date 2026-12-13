@testable import Busu
import Foundation
import Testing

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
        let all = StationMatching.results(StationMatching.sortedByName(stops), lines: [:])
        #expect(StationMatching.filter(all, query: query).map(\.id) == expected)
    }

    @Test func ranksMatchingStationsAndRefreshesTheirLines() {
        let sorted = StationMatching.sortedByName([
            stop(1, "Amara"), stop(2, "La-Mare"), stop(3, "Mare 10"), stop(4, "Mare 2"), stop(5, "Mare 2"),
        ])
        let names = StationMatching.results(sorted, lines: [:])
        #expect(StationMatching.filter(names, query: "mar").map(\.id) == [4, 3, 2, 1])

        let lines = [1: [], 4: [line(1, "25"), line(2, "9")], 5: [line(3, "6")]]
        let updated = StationMatching.results(sorted, lines: lines)
        let matches = StationMatching.filter(updated, query: "mar")
        #expect(matches.map(\.id) == [4, 5, 3, 2])
        #expect(matches.first?.lines.map(\.routeShortName) == ["9", "25"])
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

    @Test func rowsKeyBySectionAndCountPositionsWithinIt() {
        let results = StationMatching.results([stop(1, "A"), stop(2, "B"), stop(3, "C")], lines: [:])
        let rows = StationRow.rows(results.dropFirst(), section: "results")
        #expect(rows.map(\.id) == ["results-2", "results-3"])
        #expect(rows.map(\.position) == [0, 1])
        #expect(StationRow.rows(results.prefix(1), section: "favorites").map(\.id) == ["favorites-1"])
    }
}

struct StationPagingTests {
    @Test(arguments: [
        (0, 30, 100, 30), // the first rows keep the first page
        (19, 30, 100, 30),
        (20, 30, 100, 60), // ten from the end lays out the next
        (29, 30, 100, 60),
        (80, 90, 100, 100), // the last page is what's left
        (95, 100, 100, 100), // everything's out
        (5, 30, 12, 30) // a short list never grows
    ])
    func growsAPageAsTheEndNears(position: Int, current: Int, total: Int, expected: Int) {
        #expect(StationPaging.limit(afterShowing: position, current: current, total: total) == expected)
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
