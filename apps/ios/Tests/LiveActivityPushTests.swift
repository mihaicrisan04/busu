import Foundation
import Testing
@testable import Busu

/// Push registrations survive a backend that fails for a while.
@MainActor
struct LiveActivityPushTests {
    private let registration = LiveActivityPush.Registration(
        kind: .station, stopId: 155, stationName: "Unirii", expiresAt: .distantFuture
    )

    private final class Backend: LiveActivityPush.Backend {
        var startFailures = 0
        var updateFailures = 0
        var endFailures = 0
        var onStart: () async -> Void = {}
        private(set) var started: [String] = []
        private(set) var updated: [String] = []
        private(set) var ended: [String] = []

        func start(_: LiveActivityPush.Registration, pushToken: String) async throws -> String {
            await onStart()
            if startFailures > 0 {
                startFailures -= 1
                throw URLError(.notConnectedToInternet)
            }
            started.append(pushToken)
            return "row-\(started.count)"
        }

        func updateToken(id _: String, pushToken: String) async throws {
            if updateFailures > 0 {
                updateFailures -= 1
                throw URLError(.notConnectedToInternet)
            }
            updated.append(pushToken)
        }

        func end(id: String) async throws {
            if endFailures > 0 {
                endFailures -= 1
                throw URLError(.notConnectedToInternet)
            }
            ended.append(id)
        }
    }

    private func push(_ backend: Backend, defaults: UserDefaults) -> LiveActivityPush {
        LiveActivityPush(backend: backend, defaults: defaults, wait: { _ in await Task.yield() })
    }

    private func freshDefaults() -> UserDefaults {
        UserDefaults(suiteName: "LiveActivityPushTests.\(UUID().uuidString)")!
    }

    private func tokens(_ bytes: UInt8...) -> AsyncStream<Data> {
        AsyncStream { continuation in
            for byte in bytes {
                continuation.yield(Data([byte]))
            }
            continuation.finish()
        }
    }

    @Test func aFailedStartIsRetriedUntilItLands() async {
        let backend = Backend()
        backend.startFailures = 2
        let push = push(backend, defaults: freshDefaults())
        await push.keepRegistered(activityId: "a", tokens: tokens(0xAA), registration)
        #expect(backend.started == ["aa"])
        await push.end(activityId: "a")
        #expect(backend.ended == ["row-1"])
    }

    @Test func aNewTokenTakesOverFromOneStillRetrying() async {
        let backend = Backend()
        backend.startFailures = 1
        let push = push(backend, defaults: freshDefaults())
        await push.keepRegistered(activityId: "a", tokens: tokens(0xAA, 0xBB), registration)
        #expect(backend.started == ["bb"])
    }

    @Test func aFailedTokenUpdateIsRetriedUntilItLands() async {
        let backend = Backend()
        let push = push(backend, defaults: freshDefaults())
        await push.keepRegistered(activityId: "a", tokens: tokens(0xAA), registration)
        backend.updateFailures = 2
        await push.keepRegistered(activityId: "a", tokens: tokens(0xBB), registration)
        #expect(backend.started == ["aa"])
        #expect(backend.updated == ["bb"])
    }

    @Test func aFailedEndIsFinishedOnTheNextLaunch() async {
        let backend = Backend()
        let defaults = freshDefaults()
        let firstLaunch = push(backend, defaults: defaults)
        await firstLaunch.keepRegistered(activityId: "a", tokens: tokens(0xAA), registration)
        backend.endFailures = LiveActivityPush.endAttempts
        await firstLaunch.end(activityId: "a")
        #expect(backend.ended.isEmpty)

        let nextLaunch = push(backend, defaults: defaults)
        await nextLaunch.endMissing(running: [])
        #expect(backend.ended == ["row-1"])
        await nextLaunch.endMissing(running: [])
        #expect(backend.ended == ["row-1"])
    }

    @Test func anActivityEndedWhileItsStartWasInFlightIsEndedOnceItLands() async {
        let backend = Backend()
        let push = push(backend, defaults: freshDefaults())
        backend.onStart = { await push.end(activityId: "a") }
        await push.keepRegistered(activityId: "a", tokens: tokens(0xAA), registration)
        #expect(backend.ended == ["row-1"])
    }
}
