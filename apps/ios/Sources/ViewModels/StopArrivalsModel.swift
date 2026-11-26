import ConvexMobile
import Foundation

/// A station's lines: the live feed of buses approaching it, grouped per
/// line+direction, over the day's timetable, which gives lines with no bus out
/// their next pass and every line the buses after its next one.
/// `queries:stopArrivals` reads the realtime `vehicles` table, so the
/// subscription pushes a fresh, re-sorted list on every sync (~20s while a
/// client is active); the timetable is read again every quarter hour.
/// Driven from a view's `.task(id: stopId)`, or for a list's rows by
/// `LiveStationsFeed`, so both end on disappear or when the stop changes.
@MainActor
final class StopArrivalsModel: ObservableObject {
    @Published private var live: [StopArrival] = []
    /// When `live` landed: its ETAs count from then.
    private var receivedAt = Date.now
    @Published private var timetable: [StopPass] = []
    @Published private var received = false
    @Published private var timetableAnswered = false
    /// The station the data above belongs to. Resubscribing to the same one,
    /// like a list coming back on screen, keeps showing it meanwhile.
    private var stopId: Int?

    /// The rows at `date`, `starred` route ids first. Live times age as the
    /// clock runs, so a view reads them from a `TimelineView` (`StationLine.clock`).
    func lines(at date: Date, starred: Set<Int> = []) -> [StationLine] {
        StateOverride.current.hidesArrivals
            ? []
            : StationLine.merge(live: live, receivedAt: receivedAt, timetable: timetable, now: date, starred: starred)
    }

    /// The buses heading here, for the map; nil until the feed first answers.
    var liveVehicleIds: Set<String>? {
        guard received else { return nil }
        return StateOverride.current.hidesArrivals ? [] : Set(live.map(\.vehicleId))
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

    /// Read again every quarter hour; a failed read retries with the same
    /// backoff as the feed.
    private func loadTimetable(stopId: Int) async {
        var retry = Resubscribe()
        while !Task.isCancelled {
            do {
                async let next: [StopPass] = ConvexService.shared.read(
                    "actions:getStopTimetable",
                    with: ["stopId": Double(stopId)]
                )
                async let day = Self.dayTimetable(stopId: stopId)
                timetable = try await StopPass.day(await day, next: next)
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
            try? await Task.sleep(for: Self.timetableRecheck)
        }
    }

    /// Without the day's timetable each line still has its next pass.
    private static func dayTimetable(stopId: Int) async -> [StationFeed.DayRow] {
        do {
            return try await ConvexService.shared.dayTimetable(stopId: stopId)
        } catch {
            Telemetry.report(error, "stop.dayTimetable")
            return []
        }
    }

    private static let timetableRecheck: Duration = .seconds(15 * 60)
}
