@testable import Busu
import Testing

@MainActor
struct StopArrivalsModelTests {
    private struct Unanswered: Error {}

    /// A read that stays out until released, cancelled or not, as a network call does.
    @MainActor
    private final class SlowRead {
        private var waiting: CheckedContinuation<Void, Never>?
        private(set) var isOut = false

        func wait() async {
            await withCheckedContinuation { continuation in
                waiting = continuation
                isOut = true
            }
        }

        func release() {
            waiting?.resume()
            waiting = nil
        }
    }

    /// A feed that answers with no buses and stays open.
    private func noBuses(_: Int) -> AsyncThrowingStream<[StopArrival], Error> {
        AsyncThrowingStream { feed in feed.yield([]) }
    }

    private func until(_ condition: () -> Bool) async throws {
        for _ in 0 ..< 500 where !condition() {
            try await Task.sleep(for: .milliseconds(10))
        }
        try #require(condition())
    }

    /// "Try again" starts a new subscription while the old one's timetable
    /// read is still out: its late failure must not pass for the new answer.
    @Test func aTimetableReadThatOutlivedItsSubscriptionIsDropped() async throws {
        let model = StopArrivalsModel()
        let old = SlowRead()
        let first = Task {
            await model.subscribe(stopId: 7, from: StationArrivalsSource(arrivals: noBuses) { _ in
                await old.wait()
                throw Unanswered()
            })
        }
        try await until { old.isOut }
        first.cancel()

        let new = SlowRead()
        let second = Task {
            await model.subscribe(stopId: 7, from: StationArrivalsSource(arrivals: noBuses) { _ in
                await new.wait()
                return []
            })
        }
        try await until { new.isOut && model.liveVehicleIds != nil }

        old.release()
        await first.value
        #expect(!model.hasLoaded)

        new.release()
        try await until { model.hasLoaded }
        second.cancel()
    }
}
