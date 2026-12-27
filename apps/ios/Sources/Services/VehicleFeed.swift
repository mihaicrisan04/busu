import Combine
import ConvexMobile
import Foundation

/// The map's buses, from queries:liveFleet once this phone has seen the backend
/// answer it and from queries:liveVehicles until then. Trying the newer query
/// first would hold up the first buses on a backend older than the app: its
/// refusal takes a round trip, and the second try then waits behind whatever
/// else the launch downloads.
struct VehicleFeed {
    private static let fleetSeenKey = "liveFleetSeen"

    let defaults: UserDefaults
    let fleet: () -> AnyPublisher<[Vehicle], ClientError>
    let vehicles: () -> AnyPublisher<[Vehicle], ClientError>

    static let live = VehicleFeed(
        defaults: .standard,
        fleet: {
            ConvexService.shared.client.subscribe(to: "queries:liveFleet", yielding: LiveFleet.self)
                .map(\.vehicles)
                .eraseToAnyPublisher()
        },
        vehicles: { ConvexService.shared.client.subscribe(to: "queries:liveVehicles", yielding: [Vehicle].self) }
    )

    /// Any failure of the newer query but a dropped connection moves on to the
    /// older one at once, and the next launch starts there.
    func updates(onFallback: @escaping (Error) -> Void) -> AnyPublisher<[Vehicle], ClientError> {
        guard defaults.bool(forKey: Self.fleetSeenKey) else { return vehicles() }
        return fleet()
            .catch { error in
                guard !ConvexService.isDroppedChannel(error) else {
                    return Fail<[Vehicle], ClientError>(error: error).eraseToAnyPublisher()
                }
                defaults.removeObject(forKey: Self.fleetSeenKey)
                onFallback(error)
                return vehicles()
            }
            .eraseToAnyPublisher()
    }

    /// Asks the newer query once, for the next launch. Call it when the first
    /// buses are in, so it never competes with them.
    func learn() async {
        guard !defaults.bool(forKey: Self.fleetSeenKey) else { return }
        do {
            for try await _ in fleet().values {
                defaults.set(true, forKey: Self.fleetSeenKey)
                return
            }
        } catch {
            // an older backend: the older query goes on
        }
    }
}
