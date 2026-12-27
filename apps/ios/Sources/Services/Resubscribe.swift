import Combine
import ConvexMobile
import Foundation

/// Paces a subscription loop: waits 2s after a failure, doubling to 30s, and
/// starts over once an update arrives. A lone drop resubscribes on its own, so
/// only a failure that keeps repeating is worth reporting; telemetry's
/// per-category slots keep that to one report per kind of failure.
struct Resubscribe {
    static let reportAfter = 3

    private(set) var delay = Duration.seconds(2)
    private var failures = 0

    mutating func received() {
        self = Resubscribe()
    }

    /// Records a failure; true once failures have kept repeating.
    mutating func failed() -> Bool {
        failures += 1
        return failures >= Self.reportAfter
    }

    mutating func waited() {
        delay = min(delay * 2, .seconds(30))
    }
}

extension Resubscribe {
    /// Runs `operation` until it succeeds, nil once the task is cancelled,
    /// waiting out the backoff between tries. `onFailure` sees every failure,
    /// `report` only those that keep repeating.
    @MainActor
    static func retrying<T>(
        report: (Error) -> Void,
        onFailure: () -> Void = {},
        _ operation: () async throws -> T
    ) async -> T? {
        var retry = Resubscribe()
        while !Task.isCancelled {
            do {
                return try await operation()
            } catch {
                onFailure()
                if retry.failed() {
                    report(error)
                }
            }
            guard !Task.isCancelled else { break }
            try? await Task.sleep(for: retry.delay)
            retry.waited()
        }
        return nil
    }
}

extension ConvexService {
    /// `name` for as long as the task runs and `handle` says to go on,
    /// resubscribing after a dropped connection with `Resubscribe`'s backoff.
    /// Only failures that keep repeating reach `report`.
    @MainActor
    func keepSubscribed<T: Decodable>(
        to name: String,
        with args: [String: ConvexEncodable?]? = nil,
        yielding _: T.Type,
        report: (Error) -> Void,
        handle: (T) async -> Bool
    ) async {
        await keepSubscribed(to: { client.subscribe(to: name, with: args, yielding: T.self) }, report: report, handle: handle)
    }

    /// The same for a feed that picks its own query; `feed` runs again on every resubscribe.
    @MainActor
    func keepSubscribed<T>(
        to feed: () -> AnyPublisher<T, ClientError>,
        report: (Error) -> Void,
        handle: (T) async -> Bool
    ) async {
        var resubscribe = Resubscribe()
        while !Task.isCancelled {
            do {
                for try await update in feed().values {
                    resubscribe.received()
                    guard await handle(update) else { return }
                }
            } catch {
                if resubscribe.failed() {
                    report(error)
                }
            }
            guard !Task.isCancelled else { break }
            try? await Task.sleep(for: resubscribe.delay)
            resubscribe.waited()
        }
    }
}
