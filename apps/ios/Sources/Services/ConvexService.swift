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
    private let connection = ConvexConnection(
        open: { ConvexClientWithAuth(deploymentUrl: AppConfig.convexURL.absoluteString, authProvider: NoAccounts()) },
        isServerAnswering: ConvexService.isAnswering
    )
    /// Latest WebSocket state — the client only publishes changes, so this keeps
    /// the last one for late subscribers. Nil until the first connect attempt.
    let socketState = CurrentValueSubject<WebSocketState?, Never>(nil)

    private var heartbeatTask: Task<Void, Never>?
    private var watches: [AnyCancellable] = []

    private init() {
        watches = [
            connection.state.sink { [socketState] in socketState.send($0) },
            // the SDK can be most of a minute into its waits by the time the network is back
            NetworkPath.shared.arrivals.sink { [connection] in connection.reconnectIfDown() }
        ]
    }

    /// A mutation that isn't safe to repeat.
    func mutateOnce<T>(_ call: (ConvexCalls) async throws -> T) async throws -> T {
        try await connection.once(call)
    }

    func subscribe<T: Decodable>(
        to name: String,
        with args: [String: ConvexEncodable?]? = nil,
        yielding _: T.Type
    ) -> AnyPublisher<T, ClientError> {
        connection.subscribe(to: name, with: args)
    }

    /// Whether the backend answers a plain request over a connection of its own.
    static func isAnswering(within limit: Duration) async -> Bool {
        let config = URLSessionConfiguration.ephemeral
        config.timeoutIntervalForResource = TimeInterval(limit.components.seconds)
        let session = URLSession(configuration: config)
        defer { session.invalidateAndCancel() }
        let response = try? await session.data(from: AppConfig.convexURL.appending(path: "version")).1
        return (response as? HTTPURLResponse)?.statusCode == 200
    }

    /// Every action the app calls is a read-only `runQuery` wrapper, so a call
    /// that lost its channel is safe to repeat. Mutations never come through here.
    func read<T: Decodable>(_ name: String, with args: [String: ConvexEncodable?]) async throws -> T {
        let key = Self.callKey(name, args, T.self)
        return try await Self.retryingDroppedChannel {
            let call: Task<T, Error> = inFlight.call(key) { [connection] in
                try await connection.repeatable { try await $0.action(name, with: args) }
            }
            return try await Self.withDeadline(Self.readDeadline) { try await call.value }
        }
    }

    /// A query's current answer, once: the first value of a subscription,
    /// given up past `readDeadline` like any read.
    func first<T: Decodable>(_ name: String, with args: [String: ConvexEncodable?]) async throws -> T {
        try await Self.withDeadline(Self.readDeadline) { [self] in
            for try await value in subscribe(to: name, with: args, yielding: T.self).values {
                return value
            }
            throw CancellationError()
        }
    }

    /// A query's answer, again on every change, until the caller stops listening.
    func updates<T: Decodable>(_ name: String, with args: [String: ConvexEncodable?]) -> AsyncThrowingStream<T, Error> {
        AsyncThrowingStream { continuation in
            let feed = Task {
                do {
                    for try await update in subscribe(to: name, with: args, yielding: T.self).values {
                        continuation.yield(update)
                    }
                    continuation.finish()
                } catch {
                    continuation.finish(throwing: error)
                }
            }
            continuation.onTermination = { _ in feed.cancel() }
        }
    }

    /// A station's passes today (`queries:stopDayTimetable`), read once.
    func dayTimetable(stopId: Int) async throws -> [StationFeed.DayRow] {
        try await first(
            "queries:stopDayTimetable",
            with: ["stopId": Double(stopId), "now": Date.now.timeIntervalSince1970 * 1000]
        )
    }

    private let inFlight = InFlightCalls()

    static func callKey<T>(_ name: String, _ args: [String: ConvexEncodable?], _: T.Type) -> String {
        let encoded = args.keys.sorted().map { key in
            "\(key)=\((try? args[key]??.convexEncode()) ?? "null")"
        }
        return ([name, "\(T.self)"] + encoded).joined(separator: "|")
    }

    /// Generous enough for the largest read on a slow cellular link.
    static let readDeadline = Duration.seconds(30)

    struct ReadTimedOut: Error {}

    /// ConvexMobile can't cancel a call and waits as long as the socket lives for
    /// an answer a struggling backend may never send. Past the deadline the
    /// caller moves on; the call finishes in the background and its result is dropped.
    static func withDeadline<T>(
        _ deadline: Duration,
        _ operation: @escaping () async throws -> T
    ) async throws -> T {
        let outcome = Outcome<T>()
        return try await withCheckedThrowingContinuation { continuation in
            outcome.continuation = continuation
            let timer = Task {
                try await Task.sleep(for: deadline)
                outcome.finish(.failure(ReadTimedOut()))
            }
            Task {
                do {
                    try await outcome.finish(.success(operation()))
                } catch {
                    outcome.finish(.failure(error))
                }
                timer.cancel()
            }
        }
    }

    /// Resumes the caller once, with whichever of the call and the deadline lands first.
    private final class Outcome<T>: @unchecked Sendable {
        private let lock = NSLock()
        var continuation: CheckedContinuation<T, Error>?

        func finish(_ result: Result<T, Error>) {
            lock.lock()
            let pending = continuation
            continuation = nil
            lock.unlock()
            pending?.resume(with: result)
        }
    }

    /// Up to three attempts, retrying only a call the websocket dropped.
    static func retryingDroppedChannel<T>(
        delays: [Duration] = [.milliseconds(500), .seconds(2)],
        _ operation: () async throws -> T
    ) async throws -> T {
        for delay in delays {
            do {
                return try await operation()
            } catch let error where isDroppedChannel(error) {
                try await Task.sleep(for: delay * Double.random(in: 1 ... 1.25))
            }
        }
        return try await operation()
    }

    /// ConvexMobile fails a call that races the websocket (re)connecting with "channel closed",
    /// and one already sent when the connection drops with "Connection lost while action was in flight".
    static func isDroppedChannel(_ error: Error) -> Bool {
        switch error {
        case let ClientError.InternalError(msg): msg.contains("channel closed")
        case let ClientError.ServerError(msg): msg.contains("Connection lost while action was in flight")
        default: false
        }
    }

    /// The backend turned the call down because it doesn't know one of its arguments.
    static func isRejectedArgument(_ error: Error) -> Bool {
        guard case let ClientError.ServerError(msg) = error else { return false }
        return msg.contains("ArgumentValidationError")
    }

    /// The backend is older than this function.
    static func isUnknownFunction(_ error: Error) -> Bool {
        guard case let ClientError.ServerError(msg) = error else { return false }
        return msg.contains("Could not find public function")
    }

    /// the backend only fetches live vehicles and trips while a heartbeat came
    /// in the last ~5min; fire on foreground, repeat while active. A connection
    /// found down by then is replaced, and one that gets stuck meanwhile too.
    func startHeartbeat() {
        connection.reconnectIfDown()
        guard heartbeatTask == nil else { return }
        heartbeatTask = Task {
            async let _: Void = connection.rescueWhenStuck(isOnline: NetworkPath.shared.isSatisfied)
            while !Task.isCancelled {
                try? await connection.repeatable { try await $0.mutation("activity:heartbeat", with: nil) }
                try? await Task.sleep(for: .seconds(60))
            }
        }
    }

    func stopHeartbeat() {
        heartbeatTask?.cancel()
        heartbeatTask = nil
    }
}
