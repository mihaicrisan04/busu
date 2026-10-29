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
