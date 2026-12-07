import ConvexMobile
import Foundation
import SwiftUI

/// Where a station's buses and timetable come from: Convex in the app, a
/// script in tests.
struct StationArrivalsSource {
    /// The buses heading to a stop, again on every change.
    var arrivals: (_ stopId: Int) -> AsyncThrowingStream<[StopArrival], Error>
    /// The day's passes at a stop.
    var timetable: (_ stopId: Int) async throws -> [StopPass]

    static let convex = StationArrivalsSource(
        arrivals: { stopId in
            AsyncThrowingStream { continuation in
                let feed = Task {
                    do {
                        let updates = ConvexService.shared.client
                            .subscribe(to: "queries:stopArrivals", with: ["stopId": Double(stopId)], yielding: [StopArrival].self)
                            .values
                        for try await update in updates {
                            continuation.yield(update)
                        }
                        continuation.finish()
                    } catch {
                        continuation.finish(throwing: error)
                    }
                }
                continuation.onTermination = { _ in feed.cancel() }
            }
        },
        timetable: { stopId in
            async let next: [StopPass] = ConvexService.shared.read(
                "actions:getStopTimetable",
                with: ["stopId": Double(stopId)]
            )
            async let day = dayTimetable(stopId: stopId)
            return try await StopPass.day(await day, next: next)
        }
    )

    /// Without the day's timetable each line still has its next pass.
    private static func dayTimetable(stopId: Int) async -> [StationFeed.DayRow] {
        do {
            return try await ConvexService.shared.dayTimetable(stopId: stopId)
        } catch {
            Telemetry.report(error, "stop.dayTimetable")
            return []
        }
    }
}

extension EnvironmentValues {
    @Entry var stationArrivalsSource = StationArrivalsSource.convex
}

/// A station's lines: the live feed of buses approaching it, grouped per
/// line+direction, over the day's timetable, which gives lines with no bus out
/// their next pass and every line the buses after its next one.
/// `queries:stopArrivals` reads the realtime `vehicles` table, so the
/// subscription pushes a fresh, re-sorted list on every sync (~20s while a
/// client is active); the timetable is read again every quarter hour.
/// Driven from a view's `.task(id: stopId)`, or for a list's rows by
/// `LiveStationsFeed`, so both end on disappear or when the stop changes.
@MainActor @Observable
final class StopArrivalsModel {
    private var live: [StopArrival] = []
    /// When `live` landed: its ETAs count from then.
    private var receivedAt = Date.now
    private var timetable: [StopPass] = []
    private var received = false
    private var timetableAnswered = false
    /// The station the data above belongs to. Resubscribing to the same one,
    /// like a list coming back on screen, keeps showing it meanwhile.
    @ObservationIgnored private var stopId: Int?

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

    func subscribe(stopId: Int, from source: StationArrivalsSource) async {
        if stopId != self.stopId {
            self.stopId = stopId
            live = []
            received = false
            timetable = []
            timetableAnswered = false
        }
        async let timetable: Void = loadTimetable(stopId: stopId, from: source)
        await subscribeLive(stopId: stopId, from: source)
        await timetable
    }

    private func subscribeLive(stopId: Int, from source: StationArrivalsSource) async {
        var resubscribe = Resubscribe()
        while !Task.isCancelled {
            do {
                for try await update in source.arrivals(stopId) {
                    guard isCurrent(stopId) else { return }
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
    private func loadTimetable(stopId: Int, from source: StationArrivalsSource) async {
        var retry = Resubscribe()
        while !Task.isCancelled {
            do {
                let passes = try await source.timetable(stopId)
                guard isCurrent(stopId) else { return }
                timetable = passes
                retry.received()
            } catch {
                guard isCurrent(stopId) else { return }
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

    /// False for a read that outlived its subscription: its answer is dropped.
    private func isCurrent(_ stopId: Int) -> Bool {
        !Task.isCancelled && stopId == self.stopId
    }

    private static let timetableRecheck: Duration = .seconds(15 * 60)
}
