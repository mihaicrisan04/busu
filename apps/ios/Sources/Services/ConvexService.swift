import ConvexMobile
import Foundation

final class ConvexService {
    static let shared = ConvexService()
    let client: ConvexClient

    private var heartbeatTask: Task<Void, Never>?

    private init() {
        client = ConvexClient(deploymentUrl: AppConfig.convexURL.absoluteString)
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
