import ConvexMobile
import Foundation

/// Reactive feed of buses approaching a single stop. `queries:stopArrivals` reads
/// the realtime `vehicles` table, so the subscription pushes a fresh, re-sorted
/// list on every sync (~20s while a client is active). View-scoped: drive it from
/// `.task(id: stopId)` so SwiftUI tears the subscription down on disappear or when
/// the stop changes.
@MainActor
final class StopArrivalsModel: ObservableObject {
    @Published var arrivals: [StopArrival] = []
    @Published var hasLoaded = false

    func subscribe(stopId: Int) async {
        arrivals = []
        hasLoaded = false
        let convex = ConvexService.shared.client
        while !Task.isCancelled {
            do {
                for try await update in convex
                    .subscribe(
                        to: "queries:stopArrivals",
                        with: ["stopId": Double(stopId)],
                        yielding: [StopArrival].self
                    )
                    .values {
                    arrivals = update
                    hasLoaded = true
                }
            } catch {
                print("❌ Stop arrivals subscription failed: \(error)")
            }
            if Task.isCancelled {
                break
            }
            try? await Task.sleep(for: .seconds(2))
        }
    }
}
