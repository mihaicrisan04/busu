import ActivityKit
import ConvexMobile
import Foundation

/// Hands a Live Activity's push token to the backend, which keeps the activity
/// updated over APNs while the app is closed: registered on its first token,
/// told about every rotation, and ended with the activity. A failed call is
/// retried with the latest token until it lands or the activity ends. The
/// backend id is kept per activity until its end lands, so a relaunch carries
/// on with the same registration or finishes ending it.
@MainActor
final class LiveActivityPush {
    struct Registration {
        enum Kind: String {
            case bus, station
        }

        let kind: Kind
        let stopId: Int
        let stationName: String
        var vehicleId: String?
        var routeShortName: String?
        let expiresAt: Date
        /// RevenueCat's id, so the backend keeps pushing to buyers after the
        /// gift (BUSU-98); nil while the store is off.
        var appUserId: String?
    }

    protocol Backend {
        func start(_ registration: Registration, pushToken: String) async throws -> String
        func updateToken(id: String, pushToken: String) async throws
        func end(id: String) async throws
    }

    static let shared = LiveActivityPush(backend: ConvexBackend())

    /// An end that keeps failing is left for the next launch (`endMissing`).
    static let endAttempts = 3

    private let backend: Backend
    private let defaults: UserDefaults
    private let wait: (Duration) async -> Void
    /// Activities ended this session, so a registration still retrying stops.
    private var ended = Set<String>()

    init(
        backend: Backend,
        defaults: UserDefaults = .standard,
        wait: @escaping (Duration) async -> Void = { try? await Task.sleep(for: $0) }
    ) {
        self.backend = backend
        self.defaults = defaults
        self.wait = wait
    }

    func keepRegistered(_ activity: Activity<some ActivityAttributes>, _ registration: Registration) async {
        await keepRegistered(activityId: activity.id, tokens: activity.pushTokenUpdates, registration)
    }

    /// Runs for as long as the activity hands out tokens. A new token takes
    /// over from one still being retried, once its call in flight is back.
    func keepRegistered(
        activityId: String, tokens: some AsyncSequence<Data, Never>, _ registration: Registration
    ) async {
        var sending: Task<Void, Never>?
        for await token in tokens {
            sending?.cancel()
            await sending?.value
            let pushToken = token.map { String(format: "%02x", $0) }.joined()
            sending = Task { await register(activityId: activityId, pushToken: pushToken, registration) }
        }
        await sending?.value
    }

    private func register(activityId: String, pushToken: String, _ registration: Registration) async {
        var retry = Resubscribe()
        while !Task.isCancelled, !ended.contains(activityId) {
            do {
                if let id = ids[activityId] {
                    try await backend.updateToken(id: id, pushToken: pushToken)
                } else {
                    ids[activityId] = try await backend.start(registration, pushToken: pushToken)
                    if ended.contains(activityId) {
                        await end(activityId: activityId)
                    }
                }
                return
            } catch {
                if retry.failed() {
                    Telemetry.report(error, "liveActivity.register")
                }
                await wait(retry.delay)
                retry.waited()
            }
        }
    }

    /// The backend id is forgotten only once the backend has deleted it.
    func end(activityId: String) async {
        ended.insert(activityId)
        guard let id = ids[activityId] else { return }
        var retry = Resubscribe()
        for attempt in 1 ... Self.endAttempts {
            do {
                try await backend.end(id: id)
                ids[activityId] = nil
                return
            } catch {
                if attempt == Self.endAttempts {
                    Telemetry.report(error, "liveActivity.end")
                } else {
                    await wait(retry.delay)
                    retry.waited()
                }
            }
        }
    }

    /// Ends the registrations of activities that ended while the app was closed,
    /// or whose end didn't get through last time.
    func endMissing(running: Set<String>) async {
        for activityId in ids.keys where !running.contains(activityId) {
            await end(activityId: activityId)
        }
    }

    private static let idsKey = "liveActivityPush.ids"

    private var ids: [String: String] {
        get { defaults.dictionary(forKey: Self.idsKey) as? [String: String] ?? [:] }
        set { defaults.set(newValue, forKey: Self.idsKey) }
    }
}

private struct ConvexBackend: LiveActivityPush.Backend {
    func start(_ registration: LiveActivityPush.Registration, pushToken: String) async throws -> String {
        var args: [String: ConvexEncodable?] = [
            "platform": "ios",
            "kind": registration.kind.rawValue,
            "stopId": Double(registration.stopId),
            "stationName": registration.stationName,
            "expiresAt": registration.expiresAt.timeIntervalSince1970 * 1000,
            "pushToken": pushToken
        ]
        // optional fields are left out: the validators reject null
        if let vehicleId = registration.vehicleId {
            args["vehicleId"] = vehicleId
        }
        if let routeShortName = registration.routeShortName {
            args["routeShortName"] = routeShortName
        }
        if let appUserId = registration.appUserId {
            args["appUserId"] = appUserId
        }
        return try await ConvexService.shared.mutateOnce { try await $0.mutation("liveActivities:start", with: args) }
    }

    func updateToken(id: String, pushToken: String) async throws {
        try await ConvexService.shared.mutateOnce {
            try await $0.mutation("liveActivities:updateToken", with: ["id": id, "pushToken": pushToken])
        }
    }

    func end(id: String) async throws {
        try await ConvexService.shared.mutateOnce { try await $0.mutation("liveActivities:end", with: ["id": id]) }
    }
}
