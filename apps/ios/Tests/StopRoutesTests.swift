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

    @Test func withNoLinesOnThePhoneTheServedStopsAskInFull() async {
        #expect(await repository.fetchStopRoutes(stopIds: [403, 405, 777]) == network.expected([403, 405, 777]))
        #expect(network.asked[full] == [[403, 405]])

        _ = await repository.fetchStopRoutes(stopIds: [403, 405, 777])
        #expect(network.asked[full]?.count == 1) // kept
    }

    @Test func aLineThePhoneDoesNotKnowAsksInFullForItsStopsAlone() async {
        network.lines[7] = nil
        await repository.loadRoutes()
        network.lines[7] = "M31"
        #expect(await repository.fetchStopRoutes(stopIds: [403, 405, 777]) == network.expected([403, 405, 777]))
        #expect(network.asked[full] == [[405]])
    }

    @Test func linesStillLoadingAreWaitedForSoARenameInThemShows() async throws {
        for (id, name) in [25: "25", 3: "3", 7: "M30"] {
            repository.routeMap[id] = Route(routeId: id, shortName: name, longName: "Line", routeType: 3)
        }
        repository.routes = Array(repository.routeMap.values)
        network.holdsLines = true
        let load = Task { await repository.loadRoutes() }
        while network.asked[lines] == nil {
            await Task.yield()
        }
        let lookup = Task { await repository.fetchStopRoutes(stopIds: [403, 405]) }
        try await Task.sleep(for: .milliseconds(30))
        #expect(network.asked[full] == nil)

        network.holdsLines = false
        await load.value
        #expect(await lookup.value == network.expected([403, 405]))
        #expect(network.asked[full] == nil)
    }

    @Test func stopsAskedBeforeDoNotWaitForTheLines() async {
        for (id, name) in network.lines {
            repository.routeMap[id] = Route(routeId: id, shortName: name, longName: "Line", routeType: 3)
        }
        _ = await repository.fetchStopRoutes(stopIds: [403])

        network.holdsLines = true
        let load = Task { await repository.loadRoutes() }
        while network.asked[lines] == nil {
            await Task.yield()
        }
        repository.routeMap = Dictionary(uniqueKeysWithValues: network.lines.map {
            ($0, Route(routeId: $0, shortName: $1, longName: "Line", routeType: 3))
        })
        #expect(await repository.fetchStopRoutes(stopIds: [403]) == network.expected([403]))
        #expect(repository.routesLoad.state == .loading)
        network.holdsLines = false
        await load.value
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
        network.failing = [full]
        #expect(await repository.fetchStopRoutes(stopIds: [403, 777]) == nil)

        network.failing = []
        #expect(await repository.fetchStopRoutes(stopIds: [403, 777]) == network.expected([403, 777]))
        #expect(network.asked[ids]?.count == 1)
        #expect(network.asked[full] == [[403], [403]])
    }
}
