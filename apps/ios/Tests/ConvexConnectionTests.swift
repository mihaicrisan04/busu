@testable import Busu
import Combine
import ConvexMobile
import Foundation
import os
import Testing

/// A client the test connects, drops and answers for.
private final class FakeClient: ConvexCalls, @unchecked Sendable {
    let socket = PassthroughSubject<WebSocketState, Never>()
    private let lock = NSLock()
    private var queries: [(name: String, answers: PassthroughSubject<String, ClientError>)] = []
    private var pending: [CheckedContinuation<String, Error>] = []

    var asked: [String] { lock.withLock { queries.map(\.name) } }
    var calls: Int { lock.withLock { pending.count } }
    private var starts = 0
    var timesStarted: Int { lock.withLock { starts } }

    func connect() async {
        lock.withLock { starts += 1 }
    }

    func watchWebSocketState() -> AnyPublisher<WebSocketState, Never> {
        socket.eraseToAnyPublisher()
    }

    func subscribe<T: Decodable>(to name: String, with _: [String: ConvexEncodable?]?, yielding _: T.Type?) -> AnyPublisher<T, ClientError> {
        let answers = PassthroughSubject<String, ClientError>()
        lock.withLock { queries.append((name, answers)) }
        return answers.compactMap { $0 as? T }.eraseToAnyPublisher()
    }

    func mutation<T: Decodable>(_ name: String, with args: [String: ConvexEncodable?]?) async throws -> T {
        try await action(name, with: args)
    }

    func mutation(_ name: String, with args: [String: ConvexEncodable?]?) async throws {
        let _: String = try await action(name, with: args)
    }

    func action<T: Decodable>(_: String, with _: [String: ConvexEncodable?]?) async throws -> T {
        try await withCheckedThrowingContinuation { call in lock.withLock { pending.append(call) } } as! T
    }

    func push(_ value: String) {
        lock.withLock { queries.map(\.answers) }.forEach { $0.send(value) }
    }

    func answer(_ result: Result<String, Error>) {
        let calls = lock.withLock { defer { pending = [] }; return pending }
        calls.forEach { $0.resume(with: result) }
    }
}

/// A connection over fake clients, and a server that answers plain requests or doesn't.
private final class Rig: @unchecked Sendable {
    private let clients = OSAllocatedUnfairLock(initialState: [FakeClient]())
    private let server = OSAllocatedUnfairLock(initialState: (answers: false, asked: 0))
    let isOnline = CurrentValueSubject<Bool, Never>(true)
    private(set) var connection: ConvexConnection!
    private var rescue: Task<Void, Never>?

    init() {
        connection = ConvexConnection(
            open: { [clients] in
                let client = FakeClient()
                clients.withLock { $0.append(client) }
                return client
            },
            isServerAnswering: { [server] _ in
                server.withLock { $0.asked += 1; return $0.answers }
            },
            patience: { _ in .milliseconds(40) }
        )
    }

    deinit { rescue?.cancel() }

    var opened: Int { clients.withLock { $0.count } }
    var newest: FakeClient { clients.withLock { $0.last! } }
    var timesAsked: Int { server.withLock { $0.asked } }

    func answers(_ answers: Bool) {
        server.withLock { $0.answers = answers }
    }

    func startRescuing() {
        rescue = Task { [connection, isOnline] in
            await connection!.rescueWhenStuck(isOnline: isOnline.eraseToAnyPublisher())
        }
    }

    func stopRescuing() async {
        rescue?.cancel()
        await rescue?.value
    }

    func forgetClients() {
        clients.withLock { $0 = [] }
    }
}

private func until(_ condition: () -> Bool) async {
    for _ in 0 ..< 500 where !condition() {
        try? await Task.sleep(for: .milliseconds(10))
    }
    #expect(condition())
}

/// Longer than the rest before a first attempt and several rounds of patience.
private func aWhile() async {
    try? await Task.sleep(for: .milliseconds(600))
}

struct ConvexReconnectTests {
    @Test func anOpenSubscriptionMovesToTheFreshClient() {
        let rig = Rig()
        var received: [String] = []
        let feed: AnyPublisher<String, ClientError> = rig.connection.subscribe(to: "buses", with: nil)
        let watch = feed.sink(receiveCompletion: { _ in }, receiveValue: { received.append($0) })
        let first = rig.newest
        first.socket.send(.connecting)
        first.socket.send(.connected)
        first.push("old")
        first.socket.send(.connecting)

        rig.connection.reconnectIfDown()
        #expect(rig.opened == 2)
        rig.newest.socket.send(.connecting)
        #expect(rig.newest.asked.isEmpty)
        rig.newest.socket.send(.connected)
        #expect(rig.newest.asked == ["buses"])
        first.push("late")
        rig.newest.push("new")
        #expect(received == ["old", "new"])
        watch.cancel()
    }

    @Test func aConnectionThatIsUpOrWasNeverUsedIsLeftAlone() {
        let rig = Rig()
        rig.connection.reconnectIfDown()
        #expect(rig.opened == 1)
        rig.newest.socket.send(.connecting)
        rig.newest.socket.send(.connected)
        rig.connection.reconnectIfDown()
        #expect(rig.opened == 1)
    }

    /// Leaving and returning over and over on a slow network.
    @Test func aFirstAttemptUnderWayIsLeftAlone() {
        let rig = Rig()
        rig.newest.socket.send(.connecting)
        for _ in 0 ..< 20 {
            rig.connection.reconnectIfDown()
        }
        #expect(rig.opened == 1)
    }

    /// Opened without a network, which comes back.
    @Test func aFirstAttemptThatFailedIsReplaced() {
        let rig = Rig()
        rig.newest.socket.send(.connecting)
        rig.newest.socket.send(.connecting)
        rig.connection.reconnectIfDown()
        #expect(rig.opened == 2)
        rig.newest.socket.send(.connecting)
        rig.connection.reconnectIfDown()
        #expect(rig.opened == 2)
    }

    @Test func theFreshClientsStateIsTheOnePublished() {
        let rig = Rig()
        var states: [WebSocketState] = []
        let watch = rig.connection.state.sink { states.append($0) }
        let first = rig.newest
        first.socket.send(.connecting)
        first.socket.send(.connecting)
        rig.connection.reconnectIfDown()
        first.socket.send(.connected)
        #expect(states == [.connecting, .connecting])
        rig.newest.socket.send(.connecting)
        rig.newest.socket.send(.connected)
        #expect(states.last == .connected)
        watch.cancel()
    }

    @Test func aPendingCallIsSentAgainAndAnsweredOnce() async throws {
        let rig = Rig()
        let read = Task { try await rig.connection.repeatable { client -> String in try await client.action("stops", with: nil) } }
        let first = rig.newest
        await until { first.timesStarted == 1 }
        first.socket.send(.connected)
        await until { first.calls == 1 }
        first.socket.send(.connecting)
        first.socket.send(.connecting)
        rig.connection.reconnectIfDown()
        let second = rig.newest
        second.socket.send(.connected)
        await until { second.calls == 1 }
        first.answer(.success("old"))
        second.answer(.success("new"))
        #expect(try await read.value == "new")
    }

    /// The SDK holds on to a client for as long as a call on it is pending.
    @Test func nothingIsAskedOfAClientThatIsDown() async {
        let rig = Rig()
        let feed: AnyPublisher<String, ClientError> = rig.connection.subscribe(to: "buses", with: nil)
        let watch = feed.sink(receiveCompletion: { _ in }, receiveValue: { _ in })
        let read = Task { try await rig.connection.repeatable { client -> String in try await client.action("stops", with: nil) } }
        await until { rig.newest.timesStarted == 1 }
        for _ in 0 ..< 5 {
            rig.newest.socket.send(.connecting)
        }
        await aWhile()
        #expect(rig.newest.timesStarted == 1)
        #expect(rig.newest.asked.isEmpty)
        #expect(rig.newest.calls == 0)
        rig.newest.socket.send(.connected)
        #expect(rig.newest.asked == ["buses"])
        await until { rig.newest.calls == 1 }
        watch.cancel()
        read.cancel()
    }

    /// The SDK asks again by itself after a drop.
    @Test func aSubscriptionIsAskedOnceWhileItsClientStays() {
        let rig = Rig()
        let feed: AnyPublisher<String, ClientError> = rig.connection.subscribe(to: "buses", with: nil)
        let watch = feed.sink(receiveCompletion: { _ in }, receiveValue: { _ in })
        for _ in 0 ..< 3 {
            rig.newest.socket.send(.connecting)
            rig.newest.socket.send(.connected)
        }
        #expect(rig.newest.asked == ["buses"])
        watch.cancel()
    }

    @Test func aFailedCallFailsItsCaller() async {
        let rig = Rig()
        let read = Task { try await rig.connection.repeatable { client -> String in try await client.action("stops", with: nil) } }
        rig.newest.socket.send(.connected)
        await until { rig.newest.calls == 1 }
        rig.newest.answer(.failure(ClientError.InternalError(msg: "channel closed")))
        let failure = await #expect(throws: ClientError.self) { try await read.value }
        #expect(failure.map(ConvexService.isDroppedChannel) == true)
    }

    @Test func theOldClientIsLetGo() async {
        let rig = Rig()
        weak var first = rig.newest
        first?.socket.send(.connecting)
        first?.socket.send(.connecting)
        rig.connection.reconnectIfDown()
        rig.forgetClients()
        await until { first == nil }
    }
}

struct ConvexRescueTests {
    @Test func aHealthyLaunchOpensOneClientAndAsksNothing() async {
        let rig = Rig()
        rig.answers(true)
        rig.startRescuing()
        rig.newest.socket.send(.connecting)
        rig.newest.socket.send(.connected)
        await aWhile()
        #expect(rig.opened == 1)
        #expect(rig.timesAsked == 0)
    }

    @Test func aStuckAttemptIsReplacedOnceTheServerAnswers() async {
        let rig = Rig()
        rig.startRescuing()
        rig.newest.socket.send(.connecting)
        await until { rig.timesAsked >= 3 }
        #expect(rig.opened == 1)
        rig.answers(true)
        await until { rig.opened == 2 }
        rig.newest.socket.send(.connecting)
        rig.newest.socket.send(.connected)
        await aWhile()
        #expect(rig.opened == 2)
    }

    @Test func nothingIsTriedWithoutANetwork() async {
        let rig = Rig()
        rig.answers(true)
        rig.isOnline.send(false)
        rig.startRescuing()
        rig.newest.socket.send(.connecting)
        await aWhile()
        #expect(rig.timesAsked == 0)
        rig.isOnline.send(true)
        await until { rig.opened == 2 }
    }

    /// A server that turns connections away: the SDK tries again by itself.
    @Test func attemptsThatFailAreLeftToTheSDK() async {
        let rig = Rig()
        rig.answers(true)
        rig.startRescuing()
        for _ in 0 ..< 8 {
            rig.newest.socket.send(.connecting)
            try? await Task.sleep(for: .milliseconds(60))
        }
        #expect(rig.opened == 1)
        #expect(rig.timesAsked == 0)
    }

    /// Something in between lets requests through but not the websocket.
    @Test func aReplacementThatGetsStuckIsReplacedToo() async {
        let rig = Rig()
        rig.answers(true)
        rig.startRescuing()
        for opened in 1 ... 4 {
            #expect(rig.opened == opened)
            rig.newest.socket.send(.connecting)
            await until { rig.opened == opened + 1 }
        }
    }

    @Test func itStopsInTheBackground() async {
        let rig = Rig()
        rig.startRescuing()
        rig.newest.socket.send(.connecting)
        await until { rig.timesAsked >= 1 }
        await rig.stopRescuing()
        rig.answers(true)
        await aWhile()
        #expect(rig.opened == 1)
    }

    @Test func patienceDoublesUpToHalfAMinuteAndSpreadsOut() {
        for (round, seconds) in [(0, 8), (1, 16), (2, 32), (3, 32), (50, 32)] {
            let patience = ConvexConnection.patience(round: round)
            #expect(patience >= .seconds(seconds))
            #expect(patience <= .seconds(seconds) * 1.5)
        }
    }
}

struct ConnectProgressTests {
    private let start = ContinuousClock.now

    @Test func everyConnectingCountsAnAttempt() {
        var progress = ConnectProgress()
        #expect(progress.attempt == 0)
        progress.changed(to: .connecting, at: start)
        progress.changed(to: .connecting, at: start)
        #expect(progress.attempt == 2)
        #expect(progress.longestRest == .milliseconds(400))
        for _ in 0 ..< 60 {
            progress.changed(to: .connecting, at: start)
        }
        #expect(progress.longestRest == .seconds(30))
    }

    @Test func aConnectionThatLastedStartsTheWaitsOver() {
        var progress = ConnectProgress()
        for _ in 0 ..< 5 {
            progress.changed(to: .connecting, at: start)
        }
        progress.changed(to: .connected, at: start)
        progress.changed(to: .connecting, at: start + .seconds(3))
        #expect(progress.attempt == 6)
        progress.changed(to: .connected, at: start + .seconds(4))
        progress.changed(to: .connecting, at: start + .seconds(60))
        #expect(progress.attempt == 1)
    }

    @Test func aSlowFirstAttemptIsWorthReplacingAfterItsTime() {
        var progress = ConnectProgress()
        progress.changed(to: .connecting, at: start)
        #expect(!progress.isWorthReplacing(at: start + .seconds(14)))
        #expect(progress.isWorthReplacing(at: start + .seconds(15)))
    }
}
