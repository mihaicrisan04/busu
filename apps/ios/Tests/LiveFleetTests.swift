@testable import Busu
import Combine
import ConvexMobile
import Foundation
import Testing

@MainActor
struct LiveFleetTests {
    private static let vehiclesJSON = """
    [{"_id":"a","bikeAccessible":"BIKE_ACCESSIBLE","label":"851","latitude":46.7475123,"longitude":23.6,"routeColor":"#E4002B","routeId":25.0,
      "routeShortName":"25","routeType":3.0,"speed":21.0,"timestamp":"2026-11-02T09:59:30.000Z","tripId":"25_0"},
     {"_id":"b","latitude":46.0,"longitude":23.5432516,"routeId":101.0,"routeShortName":"M26","routeType":11.0,"timestamp":"2026-11-02T09:58:12.345Z"},
     {"_id":"c","label":"7","latitude":46.7,"longitude":23.6,"routeColor":"#E4002B","routeId":25.0,
      "routeShortName":"25","routeType":3.0,"timestamp":"2026-11-02T09:59:30.000Z","tripId":"25_1"}]
    """

    private static let fleetJSON = """
    {"newestFix":1793613570000.0,
     "routes":{"colors":["#E4002B",null],"ids":[25.0,101.0],"shortNames":["25","M26"],"types":[3.0,11.0]},
     "vehicles":{"ids":["a","b","c"],"labels":["851",null,"7"],"latitudes":[46.7475123,46.0,46.7],"longitudes":[23.6,23.5432516,23.6],
      "routes":[0.0,1.0,0.0],"secondsBeforeNewest":[0.0,77.655,0.0],"tripIds":["25_0",null,"25_1"]}}
    """

    private func decode<T: Decodable>(_: T.Type, _ json: String) throws -> T {
        try JSONDecoder().decode(T.self, from: Data(json.utf8))
    }

    @Test func bothQueriesGiveTheSameBuses() throws {
        let vehicles = try decode([Vehicle].self, Self.vehiclesJSON)
        #expect(vehicles.count == 3)
        #expect(try decode(LiveFleet.self, Self.fleetJSON).vehicles == vehicles)
    }

    @Test(arguments: [
        (#"["25_0",null,"25_1"]"#, #"["25_0"]"#),
        (#"["a","b","c"]"#, #"["a","b","c","d"]"#),
        ("[0.0,1.0,0.0]", "[0.0,2.0,0.0]")
    ])
    func columnsThatDoNotLineUpAreRefused(column: String, broken: String) {
        #expect(throws: DecodingError.self) {
            try decode(LiveFleet.self, Self.fleetJSON.replacingOccurrences(of: column, with: broken))
        }
    }

    // MARK: - Which query the map asks

    private typealias Buses = PassthroughSubject<[Vehicle], ClientError>

    /// Both queries, answered by the test, and the ones asked so far.
    @MainActor
    private final class Backend {
        var asked: [String] = []
        var fleet = Buses()
        var vehicles = Buses()
        let defaults: UserDefaults

        init() throws {
            let suite = "LiveFleetTests-\(UUID().uuidString)"
            defaults = try #require(UserDefaults(suiteName: suite))
        }

        var feed: VehicleFeed {
            VehicleFeed(
                defaults: defaults,
                fleet: { self.asked.append("fleet"); return self.fleet.eraseToAnyPublisher() },
                vehicles: { self.asked.append("vehicles"); return self.vehicles.eraseToAnyPublisher() }
            )
        }

        /// `learn()` with the newer query answering `outcome`.
        func learn(_ outcome: Subscribers.Completion<ClientError>? = nil) async {
            let feed = feed
            let learning = Task { await feed.learn() }
            while asked.last != "fleet" {
                await Task.yield()
            }
            try? await Task.sleep(for: .milliseconds(20))
            if let outcome {
                fleet.send(completion: outcome)
            } else {
                fleet.send([])
            }
            await learning.value
            fleet = Buses()
            asked = []
        }
    }

    private static let unknown = ClientError.ServerError(
        msg: "[Request ID: 05d1a31f5a121d25] Server Error\nCould not find public function for 'queries:liveFleet'.\n"
    )

    @Test func theOlderQueryServesUntilTheNewerOneHasAnswered() async throws {
        let backend = try Backend()
        _ = backend.feed.updates { _ in }
        #expect(backend.asked == ["vehicles"])

        await backend.learn(.failure(Self.unknown))
        _ = backend.feed.updates { _ in }
        #expect(backend.asked == ["vehicles"])

        await backend.learn()
        _ = backend.feed.updates { _ in }
        #expect(backend.asked == ["fleet"])
    }

    @Test func aBackendRolledBackFallsBackAtOnce() async throws {
        let backend = try Backend()
        await backend.learn()
        var fallbacks = 0
        var updates = 0
        let watch = backend.feed.updates { _ in fallbacks += 1 }
            .sink(receiveCompletion: { _ in }, receiveValue: { _ in updates += 1 })
        backend.fleet.send([])
        backend.fleet.send(completion: .failure(Self.unknown))
        backend.vehicles.send([])
        #expect(backend.asked == ["fleet", "vehicles"])
        #expect(updates == 2)
        #expect(fallbacks == 1)

        _ = backend.feed.updates { _ in }
        #expect(backend.asked.last == "vehicles")
        watch.cancel()
    }

    @Test func aDroppedConnectionKeepsTheNewerQuery() async throws {
        let backend = try Backend()
        await backend.learn()
        var dropped = false
        let watch = backend.feed.updates { _ in }
            .sink(receiveCompletion: { _ in dropped = true }, receiveValue: { _ in })
        backend.fleet.send(completion: .failure(ClientError.InternalError(msg: "channel closed")))
        #expect(dropped)
        _ = backend.feed.updates { _ in }
        #expect(backend.asked == ["fleet", "fleet"])
        watch.cancel()
    }
}
