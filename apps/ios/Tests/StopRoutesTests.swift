@testable import Busu
import Combine
import ConvexMobile
import Foundation
import SwiftData
import Testing

/// A small network: line id to name, and the lines at each stop in the
/// backend's order.
@MainActor
private final class Network: ConvexReading {
    var lines = [25: "25", 3: "3", 7: "M31"]
    let served = [403: [25, 3], 405: [7, 3, 25], 777: []]
    var failing: Set<String> = []
    var missing: Set<String> = []
    /// Holds the lines' answer back while set.
    var holdsLines = false
    private(set) var asked: [String: [[Int]]] = [:]

    nonisolated func read<T: Decodable>(_ name: String, with args: [String: ConvexEncodable?]) async throws -> T {
        let stops = (args["stopIds"] as? [Double] ?? []).map { Int($0) }
        let json = try await answer(name, stops: stops)
        return try JSONDecoder().decode(T.self, from: Data(json.utf8))
    }

    private func answer(_ name: String, stops: [Int]) async throws -> String {
        asked[name, default: []].append(stops)
        if failing.contains(name) {
            throw ClientError.ServerError(msg: "Server Error")
        }
        if missing.contains(name) {
            throw ClientError.ServerError(msg: "[Request ID: 05d1a31f5a121d25] Server Error\nCould not find public function for '\(name)'.\n")
        }
        let rows: [String]
        switch name {
        case "actions:getAllRoutes":
            while holdsLines {
                try await Task.sleep(for: .milliseconds(1))
            }
            rows = lines.map { #"{"_id":"r\#($0)","routeId":\#($0).0,"agencyId":2,"routeShortName":"\#($1)","routeLongName":"Line","routeType":3.0}"# }
        case "actions:getStopRouteIds":
            rows = stops.map { stop in "[\(([stop] + served[stop]!).map { "\($0).0" }.joined(separator: ","))]" }
        default:
            rows = stops.map { stop in
                let routes = served[stop]!.map { #"{"routeId":\#($0).0,"routeShortName":"\#(lines[$0]!)","routeType":3.0}"# }
                return #"{"stopId":\#(stop).0,"routes":[\#(routes.joined(separator: ","))]}"#
            }
        }
        return "[\(rows.joined(separator: ","))]"
    }

    func expected(_ stops: [Int]) -> [Int: [ConnectingRoute]] {
        Dictionary(uniqueKeysWithValues: stops.map { stop in
            (stop, served[stop]!.map { ConnectingRoute(routeId: $0, routeShortName: lines[$0]!, routeType: 3) })
        })
    }
}

/// The lines per stop: ids from the backend joined with the phone's own lines.
@MainActor
struct StopRoutesTests {
    private let ids = "actions:getStopRouteIds"
    private let full = "actions:getStopRoutes"
    private let lines = "actions:getAllRoutes"
    private let network = Network()
    private let repository: TransitDataRepository

    init() throws {
        let schema = Schema([LocalRoute.self, LocalShape.self, ShapeCacheMetadata.self, LocalSchedule.self, FavoriteRoute.self])
        let container = try ModelContainer(
            for: schema,
            configurations: [ModelConfiguration(schema: schema, isStoredInMemoryOnly: true)]
        )
        repository = TransitDataRepository(
            container: container,
            reader: network,
            socketState: Empty().eraseToAnyPublisher(),
            networkPath: Empty().eraseToAnyPublisher()
        ) { _, _ in }
    }

    /// The phone already holds these lines.
    private func hold(_ names: [Int: String]) {
        repository.routeMap = Dictionary(uniqueKeysWithValues: names.map {
            ($0, Route(routeId: $0, shortName: $1, longName: "Line", routeType: 3))
        })
        repository.routes = Array(repository.routeMap.values)
    }

    /// Starts a load of the lines that stays unanswered while `holdsLines`.
    private func startHeldLoad() async -> Task<Void, Never> {
        network.holdsLines = true
        let load = Task { await repository.loadRoutes() }
        while network.asked[lines] == nil {
            await Task.yield()
        }
        return load
    }

    @Test func knownLinesComeOutAsTheFullAnswerHasThem() async {
        await repository.loadRoutes()
        #expect(await repository.fetchStopRoutes(stopIds: [403, 405, 777]) == network.expected([403, 405, 777]))
        #expect(network.asked[full] == nil)
    }

    @Test func onlyStopsNotAskedBeforeHitTheNetwork() async {
        await repository.loadRoutes()
        _ = await repository.fetchStopRoutes(stopIds: [403, 777])
        #expect(await repository.fetchStopRoutes(stopIds: [403, 405, 777]) == network.expected([403, 405, 777]))
        #expect(network.asked[ids] == [[403, 777], [405]])
    }

    @Test func withNoLinesOnThePhoneTheFullAnswerIsAskedForDirectly() async {
        #expect(await repository.fetchStopRoutes(stopIds: [403, 405, 777]) == network.expected([403, 405, 777]))
        #expect(network.asked[full] == [[403, 405, 777]])
        #expect(network.asked[ids] == nil)

        _ = await repository.fetchStopRoutes(stopIds: [403, 405, 777])
        #expect(network.asked[full]?.count == 1) // kept
    }

    @Test func aBackendWithoutTheIdsIsAskedInFull() async {
        hold(network.lines)
        network.missing = [ids]
        #expect(await repository.fetchStopRoutes(stopIds: [403, 405, 777]) == network.expected([403, 405, 777]))
        #expect(network.asked[full] == [[403, 405, 777]])
    }

    @Test func anyOtherFailureOfTheIdsFailsTheLookup() async {
        hold(network.lines)
        network.failing = [ids]
        #expect(await repository.fetchStopRoutes(stopIds: [403]) == nil)
        #expect(network.asked[full] == nil)
    }

    @Test func aLineThePhoneDoesNotKnowAsksInFullForItsStopsAlone() async {
        network.lines[7] = nil
        await repository.loadRoutes()
        network.lines[7] = "M31"
        #expect(await repository.fetchStopRoutes(stopIds: [403, 405, 777]) == network.expected([403, 405, 777]))
        #expect(network.asked[full] == [[405]])
    }

    @Test func anUnknownLineWaitsForTheLinesOnTheirWay() async throws {
        hold([25: "25", 3: "3"])
        let load = await startHeldLoad()
        let lookup = Task { await repository.fetchStopRoutes(stopIds: [403, 405]) }
        try await Task.sleep(for: .milliseconds(30))
        #expect(network.asked[ids] == [[403, 405]])
        #expect(network.asked[full] == nil)

        network.holdsLines = false
        await load.value
        #expect(await lookup.value == network.expected([403, 405]))
        #expect(network.asked[full] == nil)
    }

    @Test func hungLinesHoldUpNeitherKnownStopsNorLookupsBehindOneThatWaits() async {
        hold([25: "25", 3: "3"])
        let load = await startHeldLoad()
        let waiting = Task { await repository.fetchStopRoutes(stopIds: [405]) } // line 7 is unknown
        while network.asked[ids] == nil {
            await Task.yield()
        }

        #expect(await repository.fetchStopRoutes(stopIds: [403]) == network.expected([403]))
        #expect(await repository.fetchStopRoutes(stopIds: [403]) == network.expected([403])) // cached
        #expect(repository.routesLoad.state == .loading)

        network.holdsLines = false
        await load.value
        #expect(await waiting.value == network.expected([405]))
    }

    @Test func aRenamedLineShowsItsNewNameOnceTheLinesReload() async {
        await repository.loadRoutes()
        _ = await repository.fetchStopRoutes(stopIds: [405])

        network.lines[7] = "M32"
        repository.routeMap[7] = Route(routeId: 7, shortName: "M32", longName: "Line", routeType: 3)
        #expect(await repository.fetchStopRoutes(stopIds: [405]) == network.expected([405]))
        #expect(network.asked[ids]?.count == 1)
    }

    @Test func aFailedFullAnswerFailsTheLookupAndTheRetryAsksOnlyForIt() async {
        hold([7: "M31"])
        network.failing = [full]
        #expect(await repository.fetchStopRoutes(stopIds: [403, 777]) == nil)

        network.failing = []
        #expect(await repository.fetchStopRoutes(stopIds: [403, 777]) == network.expected([403, 777]))
        #expect(network.asked[ids]?.count == 1)
        #expect(network.asked[full] == [[403], [403]])
    }
}
