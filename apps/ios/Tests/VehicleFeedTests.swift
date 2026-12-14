@testable import Busu
import Combine
import ConvexMobile
import Observation
import SwiftData
import Testing

/// `vehicleIds` is what "is this bus still live" reads: it changes when a bus
/// joins or leaves the feed, never when buses only move.
@MainActor
struct VehicleFeedTests {
    private struct NoReads: ConvexReading {
        func read<T: Decodable>(_: String, with _: [String: ConvexEncodable?]) async throws -> T {
            throw CancellationError()
        }
    }

    private func repository() throws -> TransitDataRepository {
        let schema = Schema([LocalRoute.self, LocalShape.self, ShapeCacheMetadata.self, LocalSchedule.self, FavoriteRoute.self])
        let container = try ModelContainer(
            for: schema,
            configurations: [ModelConfiguration(schema: schema, isStoredInMemoryOnly: true)]
        )
        return TransitDataRepository(
            container: container,
            reader: NoReads(),
            socketState: Just(WebSocketState?.none).eraseToAnyPublisher(),
            networkPath: Just(Bool?.none).eraseToAnyPublisher(),
            capture: { _, _ in }
        )
    }

    private func fleet(_ ids: [String], latitude: Double = 46.77) -> [Vehicle] {
        ids.map {
            Vehicle(
                _id: $0, label: nil, latitude: latitude, longitude: 23.62, timestamp: "2026-12-07T10:00:00Z", speed: nil,
                routeId: 25, tripId: "25_0", routeShortName: "25", routeColor: nil, routeType: 3,
                wheelchairAccessible: nil, bikeAccessible: nil
            )
        }
    }

    /// Whether `change` invalidates someone reading `vehicleIds`.
    private func readersOfVehicleIdsHear(_ repository: TransitDataRepository, _ change: () -> Void) -> Bool {
        var heard = false
        withObservationTracking {
            _ = repository.vehicleIds
        } onChange: {
            heard = true
        }
        change()
        return heard
    }

    #if DEBUG
        @Test func frozenMapKeepsItsBusesWithoutStoppingTheFeed() throws {
            let repository = try repository()
            repository.vehicles = fleet(["a"])
            repository.freezeMapFleet(true)
            repository.vehicles = fleet(["b"])
            repository.freezeMapFleet(true)
            #expect(repository.isLiveOnMap("a"))
            #expect(!repository.isLiveOnMap("b"))
            #expect(repository.mapVehicles.map(\.id) == ["a"])
            #expect(repository.vehicleIds == ["b"])
            repository.vehicles = fleet(["c"])
            repository.freezeMapFleet(false)
            #expect(repository.mapVehicles.map(\.id) == ["c"])
            #expect(!repository.isLiveOnMap("a"))
            #expect(repository.isLiveOnMap("c"))
        }
    #endif

    @Test func itFollowsTheFeed() throws {
        let repository = try repository()
        repository.vehicles = fleet(["a", "b"])
        #expect(repository.vehicleIds == ["a", "b"])

        repository.vehicles = fleet(["b", "c"])
        #expect(repository.vehicleIds == ["b", "c"])

        repository.vehicles = []
        #expect(repository.vehicleIds.isEmpty)
    }

    @Test func busesThatOnlyMoveDisturbNoOneAskingWhoIsOut() throws {
        let repository = try repository()
        repository.vehicles = fleet(["a", "b"])

        let moved = readersOfVehicleIdsHear(repository) {
            repository.vehicles = fleet(["a", "b"], latitude: 46.78)
        }
        #expect(!moved)
    }

    @Test func aBusLeavingTheFeedIsHeard() throws {
        let repository = try repository()
        repository.vehicles = fleet(["a", "b"])

        let left = readersOfVehicleIdsHear(repository) {
            repository.vehicles = fleet(["a"])
        }
        #expect(left)
    }
}
