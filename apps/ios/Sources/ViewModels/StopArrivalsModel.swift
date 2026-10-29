import ConvexMobile
import Foundation

/// Reactive feed of buses approaching a single stop. `queries:stopArrivals` reads
/// the realtime `vehicles` table, so the subscription pushes a fresh, re-sorted
/// list on every sync (~20s while a client is active). View-scoped: drive it from
/// `.task(id: stopId)` so SwiftUI tears the subscription down on disappear or when
/// the stop changes.
@MainActor
final class StopArrivalsModel: ObservableObject {
    @Published private var live: [StopArrival] = []
    @Published private var received = false

    var arrivals: [StopArrival] {
        StateOverride.current.hidesArrivals ? [] : live
    }

    var hasLoaded: Bool {
        received && !StateOverride.current.holdsArrivals
    }

    func subscribe(stopId: Int) async {
        live = []
        received = false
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
}
