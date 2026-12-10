import Combine
import ConvexMobile
import os
import Sentry

/// What the Convex socket and the network were doing when a read failed on
/// transport. A socket that never finished connecting and a half-open one both
/// end in the same read timeout; these tags tell them apart (BUSU-166).
final class TransportWatch {
    static let shared = TransportWatch()

    /// At launch, so the trail's ages count from it.
    static func start() {
        _ = shared
    }

    private let trail = OSAllocatedUnfairLock(initialState: TransportTrail(launchedAt: .now))
    private var watches: [AnyCancellable] = []

    private init() {
        watches = [
            ConvexService.shared.socketState.sink { [trail] state in
                trail.withLock { $0.socketChanged(to: state, at: .now) }
            },
            NetworkPath.shared.reading.compactMap { $0 }.sink { [trail] reading in
                trail.withLock { $0.networkChanged(to: reading, at: .now) }
            }
        ]
    }

    func annotate(_ scope: Scope) {
        trail.withLock { $0 }.annotate(scope, at: .now)
    }
}

/// The socket's and the network's latest changes since launch.
struct TransportTrail {
    typealias Instant = ContinuousClock.Instant

    let launchedAt: Instant
    /// Nil until the client first tries to connect.
    private(set) var socket: WebSocketState?
    private(set) var socketSince: Instant
    private(set) var everConnected = false
    private(set) var network: NetworkReading?
    private(set) var networkChangedAt: Instant?

    static let recentNetworkChange = Duration.seconds(30)

    init(launchedAt: Instant) {
        self.launchedAt = launchedAt
        socketSince = launchedAt
    }

    mutating func socketChanged(to state: WebSocketState?, at now: Instant) {
        guard state != socket else { return }
        socket = state
        socketSince = now
        everConnected = everConnected || state == .connected
    }

    /// The first reading isn't a change, and neither is a path update on the same interface.
    mutating func networkChanged(to reading: NetworkReading, at now: Instant) {
        if let network, network.interface != reading.interface {
            networkChangedAt = now
        }
        network = reading
    }

    func annotate(_ scope: Scope, at now: Instant) {
        for (key, value) in tags(at: now) {
            scope.setTag(value: value, key: key)
        }
        scope.setContext(value: details(at: now), key: "transport")
    }

    func tags(at now: Instant) -> [String: String] {
        var tags = [
            "ws.state": socket.map { String(describing: $0) } ?? "unknown",
            "ws.state_age_s": Self.ageBucket(now - socketSince),
            "ws.ever_connected": String(everConnected),
            "net.interface": network?.interface.rawValue ?? "unknown",
            "net.changed_recently": String(networkChangedAt.map { now - $0 < Self.recentNetworkChange } ?? false)
        ]
        if let network {
            tags["net.expensive"] = String(network.isExpensive)
            tags["net.constrained"] = String(network.isConstrained)
        }
        return tags
    }

    /// The raw seconds behind the bucketed tags.
    func details(at now: Instant) -> [String: Any] {
        var details: [String: Any] = [
            "ws_state_age_s": Self.tenths(now - socketSince),
            "since_launch_s": Self.tenths(now - launchedAt)
        ]
        if let networkChangedAt {
            details["net_changed_s_ago"] = Self.tenths(now - networkChangedAt)
        }
        return details
    }

    /// Few enough values to stay a useful tag.
    static func ageBucket(_ age: Duration) -> String {
        switch seconds(age) {
        case ..<5: "<5"
        case ..<15: "5-15"
        case ..<30: "15-30"
        case ..<60: "30-60"
        default: ">60"
        }
    }

    private static func seconds(_ duration: Duration) -> Double {
        let (seconds, attoseconds) = duration.components
        return Double(seconds) + Double(attoseconds) / 1e18
    }

    private static func tenths(_ duration: Duration) -> Double {
        (seconds(duration) * 10).rounded() / 10
    }
}
