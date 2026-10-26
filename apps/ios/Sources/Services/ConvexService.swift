import Combine
import ConvexMobile
import Foundation

/// One-shot reads: `ConvexService` in the app, a scripted fake in tests.
protocol ConvexReading {
    func read<T: Decodable>(_ name: String, with args: [String: ConvexEncodable?]) async throws -> T
}

extension ConvexReading {
    func read<T: Decodable>(_ name: String) async throws -> T {
        try await read(name, with: [:])
    }
}

final class ConvexService: ConvexReading {
    static let shared = ConvexService()
    let client: ConvexClient
    /// Latest WebSocket state — the client only publishes changes, so this keeps
    /// the last one for late subscribers. Nil until the first connect attempt.
    let socketState = CurrentValueSubject<WebSocketState?, Never>(nil)

    private var heartbeatTask: Task<Void, Never>?
    private var socketWatch: AnyCancellable?

    private init() {
        client = ConvexClient(deploymentUrl: AppConfig.convexURL.absoluteString)
        socketWatch = client.watchWebSocketState().sink { [socketState] in socketState.send($0) }
    }

    /// Every action the app calls is a read-only `runQuery` wrapper, so a call
    /// that lost its channel is safe to repeat. Mutations never come through here.
    func read<T: Decodable>(_ name: String, with args: [String: ConvexEncodable?]) async throws -> T {
        try await Self.retryingDroppedChannel { try await client.action(name, with: args) }
    }

    /// Up to three attempts, retrying only the dropped channel ConvexMobile throws
    /// when a call races the websocket (re)connecting.
    static func retryingDroppedChannel<T>(
        delays: [Duration] = [.milliseconds(500), .seconds(2)],
        _ operation: () async throws -> T
    ) async throws -> T {
        for delay in delays {
            do {
                return try await operation()
            } catch ClientError.InternalError(msg: "channel closed") {
                try await Task.sleep(for: delay * Double.random(in: 1 ... 1.25))
            }
        }
        return try await operation()
    }

    /// First wait before a failed subscription resubscribes; callers double it
    /// per failure up to 30s and reset it on the next update.
    static let resubscribeBackoff = Duration.seconds(2)

    /// the backend only fetches live vehicles and trips while a heartbeat came
    /// in the last ~5min; fire on foreground, repeat while active
    func startHeartbeat() {
        guard heartbeatTask == nil else { return }
        heartbeatTask = Task {
            while !Task.isCancelled {
                try? await client.mutation("activity:heartbeat")
                try? await Task.sleep(for: .seconds(60))
            }
        }
    }

    func stopHeartbeat() {
        heartbeatTask?.cancel()
        heartbeatTask = nil
    }
}
