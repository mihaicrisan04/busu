import Combine
import ConvexMobile
import Foundation

final class ConvexService {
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

    /// the backend's realtime sync crons are armed by activity:heartbeat and
    /// disarm ~5min after the last one; fire on foreground, repeat while active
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
