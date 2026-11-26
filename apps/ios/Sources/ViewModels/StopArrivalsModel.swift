import ConvexMobile
import Foundation

/// A station's lines: the live feed of buses approaching it, grouped per
/// line+direction, plus the next scheduled pass for lines with no bus out.
/// `queries:stopArrivals` reads the realtime `vehicles` table, so the
/// subscription pushes a fresh, re-sorted list on every sync (~20s while a
/// client is active); the timetable is read once and again only after its
/// soonest pass goes by. View-scoped: drive it from `.task(id: stopId)` so
/// SwiftUI tears both down on disappear or when the stop changes.
@MainActor
final class StopArrivalsModel: ObservableObject {
    @Published private var live: [StopArrival] = []
    /// When `live` landed: its ETAs count from then.
    private var receivedAt = Date.now
    @Published private var timetable: [StopPass] = []
    @Published private var received = false
    @Published private var timetableAnswered = false
    /// The station the data above belongs to. A row scrolling back into view
    /// resubscribes to the same one and keeps showing it meanwhile.
    private var stopId: Int?

    /// The rows at `date`. Live times age as the clock runs, so a view reads
    /// them from a `TimelineView` (`StationLine.clock`).
    func lines(at date: Date) -> [StationLine] {
        StateOverride.current.hidesArrivals
            ? []
            : StationLine.merge(live: live, receivedAt: receivedAt, timetable: timetable, now: date)
    }

    /// Live buses show as soon as they land; an empty list waits for the
    /// timetable too, so the empty state never flashes before scheduled rows.
    var hasLoaded: Bool {
        received && (timetableAnswered || !live.isEmpty) && !StateOverride.current.holdsArrivals
    }

    func subscribe(stopId: Int) async {
        if stopId != self.stopId {
            self.stopId = stopId
            live = []
            received = false
            timetable = []
            timetableAnswered = false
        }
        async let timetable: Void = loadTimetable(stopId: stopId)
        await subscribeLive(stopId: stopId)
        await timetable
    }

    private func subscribeLive(stopId: Int) async {
        let convex = ConvexService.shared.client
        var resubscribe = Resubscribe()
        while !Task.isCancelled {
            do {
                for try await update in convex
                    .subscribe(
                        to: "queries:stopArrivals",
                        with: ["stopId": Double(stopId)],
                        yielding: [StopArrival].self
                    )
                    .values {
                    receivedAt = .now
                    live = update
                    received = true
                    resubscribe.received()
                }
            } catch {
                if resubscribe.failed() {
                    Telemetry.report(error, "stop.arrivals")
                }
            }
            if Task.isCancelled {
                break
            }
            try? await Task.sleep(for: resubscribe.delay)
            resubscribe.waited()
        }
    }

    /// Read again once the soonest pass goes by, or every so often while none
    /// is left today; a failed read retries with the same backoff as the feed.
    private func loadTimetable(stopId: Int) async {
        var retry = Resubscribe()
        while !Task.isCancelled {
            do {
                timetable = try await ConvexService.shared.read(
                    "actions:getStopTimetable",
                    with: ["stopId": Double(stopId)]
                )
                retry.received()
            } catch {
                timetableAnswered = true
                if retry.failed() {
                    Telemetry.report(error, "stop.timetable")
                }
                try? await Task.sleep(for: retry.delay)
                retry.waited()
                continue
            }
            timetableAnswered = true
            let wait = timetable.map(\.date).min().map { max($0.timeIntervalSinceNow + 60, 60) } ?? Self.emptyTimetableRecheck
            try? await Task.sleep(for: .seconds(wait))
        }
    }

    private static let emptyTimetableRecheck: TimeInterval = 15 * 60
}
