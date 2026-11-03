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
    @Published private var timetable: [StopPass] = []
    @Published private var received = false
    @Published private var timetableAnswered = false
    /// The station the data above belongs to. A row scrolling back into view
    /// resubscribes to the same one and keeps showing it meanwhile.
    private var stopId: Int?

    var lines: [StationLine] {
        StateOverride.current.hidesArrivals
            ? []
            : StationLine.merge(live: live, timetable: timetable, now: .now)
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

    private func loadTimetable(stopId: Int) async {
        while !Task.isCancelled {
            do {
                timetable = try await ConvexService.shared.read(
                    "actions:getStopTimetable",
                    with: ["stopId": Double(stopId)]
                )
            } catch {
                Telemetry.report(error, "stop.timetable")
            }
            timetableAnswered = true
            guard let soonest = timetable.map(\.date).min() else {
                return
            }
            try? await Task.sleep(for: .seconds(max(soonest.timeIntervalSinceNow + 60, 60)))
        }
    }
}
