import Combine
import ConvexMobile
import Foundation

/// The backend as the app sees it: `ConvexService` over the deployment, or the
/// bundled fixtures while the Maestro flows drive a Debug build.
protocol Backend: ConvexReading {
    /// Latest WebSocket state. Nil until the first connect attempt.
    var socketState: CurrentValueSubject<WebSocketState?, Never> { get }

    func subscribe<T: Decodable>(
        to name: String,
        with args: [String: ConvexEncodable?],
        yielding output: T.Type
    ) -> AnyPublisher<T, ClientError>

    func startHeartbeat()
    func stopHeartbeat()
}

enum AppBackend {
    static let current: any Backend = {
        #if DEBUG
            if E2EFixtures.isOn {
                return FixtureBackend()
            }
        #endif
        return ConvexService.shared
    }()

    /// Fixtures need no network, so a simulator without one must not read as offline.
    static var networkPath: AnyPublisher<Bool?, Never> {
        E2EFixtures.isOn
            ? Just(true).eraseToAnyPublisher()
            : NetworkPath.shared.isSatisfied.eraseToAnyPublisher()
    }
}

/// The Maestro flows in `e2e/` launch Debug builds with the `e2eFixtures`
/// argument: data comes from the bundled fixtures and nothing is sent anywhere.
/// Release never runs this way.
enum E2EFixtures {
    static let isOn: Bool = {
        #if DEBUG
            // Maestro passes `arguments: { e2eFixtures: true }` as two bare words
            let arguments = ProcessInfo.processInfo.arguments
            return zip(arguments, arguments.dropFirst()).contains { $0 == "e2eFixtures" && $1 == "true" }
        #else
            return false
        #endif
    }()
}
