import Combine
import ConvexMobile
import Foundation
import os

/// What the app asks of a Convex client, so tests can script one.
protocol ConvexCalls: AnyObject {
    /// Starts connecting, without waiting for it.
    func connect() async
    func subscribe<T: Decodable>(to name: String, with args: [String: ConvexEncodable?]?, yielding output: T.Type?) -> AnyPublisher<T, ClientError>
    func mutation<T: Decodable>(_ name: String, with args: [String: ConvexEncodable?]?) async throws -> T
    func mutation(_ name: String, with args: [String: ConvexEncodable?]?) async throws
    func action<T: Decodable>(_ name: String, with args: [String: ConvexEncodable?]?) async throws -> T
    func watchWebSocketState() -> AnyPublisher<WebSocketState, Never>
}

/// Busu has no accounts.
struct NoAccounts: AuthProvider {
    func login(onIdToken _: @Sendable @escaping (String?) -> Void) async throws {}
    func logout() async throws {}
    func loginFromCache(onIdToken _: @Sendable @escaping (String?) -> Void) async throws {}
    func extractIdToken(from _: Void) -> String {
        ""
    }
}

extension ConvexClientWithAuth: ConvexCalls where T == Void {
    /// Signing out is the SDK's one call that connects and doesn't wait for an answer.
    func connect() async {
        await logout()
    }
}

/// One SDK client. Dropped, it waits longer after every failed attempt. It
/// closes with its last reference, and a call made while it's down holds one
/// until it's up, so calls wait here for the connection instead.
final class ConvexLink {
    let client: ConvexCalls
    /// How many clients in a row got stuck before this one.
    let stuckBefore: Int
    let progress = CurrentValueSubject<ConnectProgress, Never>(ConnectProgress())
    private var watch: AnyCancellable?
    private let connecting = OSAllocatedUnfairLock(initialState: false)

    init(client: ConvexCalls, stuckBefore: Int = 0) {
        self.client = client
        self.stuckBefore = stuckBefore
        watch = client.watchWebSocketState().sink { [progress] state in
            var next = progress.value
            next.changed(to: state, at: .now)
            progress.send(next)
        }
    }

    /// The client, once it's up. The first to ask starts it.
    var connected: AnyPublisher<ConvexCalls, Never> {
        let isFirst = connecting.withLock { started in
            defer { started = true }
            return !started
        }
        if isFirst {
            Task { [client] in await client.connect() }
        }
        return progress.filter { $0.state == .connected }.first().map { [client] _ in client }.eraseToAnyPublisher()
    }
}

/// How a client's attempts to connect are going. The SDK reports `connecting`
/// again after every failed attempt, so these count them.
struct ConnectProgress {
    typealias Instant = ContinuousClock.Instant

    /// The SDK drops a connection that is silent for 30s, so one that lasted
    /// longer had answered, and that starts its waits over.
    private static let answeredAfter = Duration.seconds(35)
    /// The SDK puts no limit on an attempt, and at a 2.6s round trip DNS, TCP,
    /// TLS and the websocket take 10s.
    static let firstConnect = Duration.seconds(15)

    /// Nil until the client starts connecting.
    private(set) var state: WebSocketState?
    /// Which try in a row this is.
    private(set) var attempt = 0
    private(set) var hasConnected = false
    private var since = Instant.now

    mutating func changed(to state: WebSocketState, at now: Instant) {
        if state == .connected {
            hasConnected = true
        } else {
            if self.state == .connected, now - since > Self.answeredAfter {
                attempt = 0
            }
            attempt += 1
        }
        self.state = state
        since = now
    }

    /// Down, and past the first attempt, which a slow network may need all of
    /// `firstConnect` for: replacing that one on every return would keep the app
    /// from ever connecting.
    func isWorthReplacing(at now: Instant) -> Bool {
        guard state == .connecting else { return false }
        return hasConnected || attempt > 1 || now - since >= Self.firstConnect
    }

    /// The longest the SDK rests before this attempt: two random waits, each up
    /// to 100ms and doubling up to 15s.
    var longestRest: Duration {
        min(.milliseconds(100) * (1 << min(max(attempt - 1, 0), 8)), .seconds(15)) * 2
    }
}

/// The app's connection to Convex. Nothing can cut the SDK's waits between
/// attempts short, and an attempt the server never answers hangs for good. A
/// fresh client connects at once, so either way one takes over and every open
/// subscription and repeatable call moves to it.
final class ConvexConnection {
    private let current: CurrentValueSubject<ConvexLink, Never>
    private let open: () -> ConvexCalls
    private let isServerAnswering: (_ within: Duration) async -> Bool
    private let patience: (_ round: Int) -> Duration
    private let replacing = NSLock()

    init(
        open: @escaping () -> ConvexCalls,
        isServerAnswering: @escaping (_ within: Duration) async -> Bool,
        patience: @escaping (_ round: Int) -> Duration = ConvexConnection.patience
    ) {
        self.open = open
        self.isServerAnswering = isServerAnswering
        self.patience = patience
        current = CurrentValueSubject(ConvexLink(client: open()))
    }

    /// How long an attempt may go without connecting or failing before it counts
    /// as stuck: twice as long each round, up to 32s, and stretched at random so
    /// phones that lose the server together spread out.
    static func patience(round: Int) -> Duration {
        .seconds(8 << min(round, 2)) * Double.random(in: 1 ... 1.5)
    }

    var client: ConvexCalls {
        current.value.client
    }

    var state: AnyPublisher<WebSocketState, Never> {
        current.map(\.progress).switchToLatest().compactMap(\.state).eraseToAnyPublisher()
    }

    /// A query's answers, asked again on every fresh client.
    func subscribe<T: Decodable>(to name: String, with args: [String: ConvexEncodable?]?) -> AnyPublisher<T, ClientError> {
        current.setFailureType(to: ClientError.self)
            .map { link in
                link.connected.setFailureType(to: ClientError.self)
                    .flatMap { $0.subscribe(to: name, with: args, yielding: T.self) }
            }
            .switchToLatest()
            .eraseToAnyPublisher()
    }

    /// Only for a call that is safe to repeat: one still pending when a fresh
    /// client takes over is sent again.
    func repeatable<T>(_ call: @escaping (ConvexCalls) async throws -> T) async throws -> T {
        let answers = current.map { link in
            link.connected.flatMap { client in
                Future<Result<T, Error>, Never> { answer in
                    Task {
                        do {
                            try await answer(.success(.success(call(client))))
                        } catch {
                            answer(.success(.failure(error)))
                        }
                    }
                }
            }
        }
        for await answer in answers.switchToLatest().first().values {
            return try answer.get()
        }
        throw CancellationError()
    }

    /// For when connecting has just become possible again: back in the app, or
    /// back on a network.
    func reconnectIfDown() {
        let link = current.value
        if link.progress.value.isWorthReplacing(at: .now) {
            replace(link, stuckBefore: 0)
        }
    }

    /// Runs while someone needs live data. Attempts that fail are left to the
    /// SDK, which tries again by itself. One that is stuck is given up once the
    /// server answers a plain request: that went through everything a connection
    /// needs, and started later.
    func rescueWhenStuck(isOnline: AnyPublisher<Bool, Never>) async {
        var rescue: Task<Void, Never>?
        defer { rescue?.cancel() }
        let changes = current
            .map { link in link.progress.map { (link, $0) } }
            .switchToLatest()
            .combineLatest(isOnline.removeDuplicates())
            .buffer(size: 1, prefetch: .byRequest, whenFull: .dropOldest)
        for await ((link, progress), online) in changes.values {
            rescue?.cancel()
            guard online, progress.state == .connecting else { continue }
            rescue = Task { await replaceOnceAnswered(link, after: progress.longestRest) }
        }
    }

    private func replaceOnceAnswered(_ link: ConvexLink, after rest: Duration) async {
        var round = link.stuckBefore
        try? await Task.sleep(for: rest + patience(round))
        while !Task.isCancelled {
            let limit = patience(round)
            let nextTry = ContinuousClock.now + limit
            if await isServerAnswering(limit) {
                guard !Task.isCancelled else { return }
                return replace(link, stuckBefore: link.stuckBefore + 1)
            }
            try? await Task.sleep(until: nextTry)
            round += 1
        }
    }

    private func replace(_ link: ConvexLink, stuckBefore: Int) {
        replacing.withLock {
            guard current.value === link, link.progress.value.state != .connected else { return }
            current.send(ConvexLink(client: open(), stuckBefore: stuckBefore))
        }
        // letting go of the last reference waits for the client's threads, so never on the caller's
        Task.detached(priority: .utility) {
            try? await Task.sleep(for: .seconds(1))
            withExtendedLifetime(link) {}
        }
    }
}
