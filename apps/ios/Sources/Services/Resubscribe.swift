import Foundation

/// Paces a subscription loop: waits 2s after a failure, doubling to 30s, and
/// starts over once an update arrives. A lone drop resubscribes on its own, so
/// only a failure that keeps repeating is worth reporting.
struct Resubscribe {
    static let reportAfter = 3

    private(set) var delay = Duration.seconds(2)
    private var failures = 0

    mutating func received() {
        self = Resubscribe()
    }

    /// Records a failure; true when it's the one to report.
    mutating func failed() -> Bool {
        failures += 1
        return failures == Self.reportAfter
    }

    mutating func waited() {
        delay = min(delay * 2, .seconds(30))
    }
}
