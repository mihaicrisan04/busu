import SwiftUI

/// The stops block in the route detail — the timeline for a direction, or a
/// titled spinner while the bundle is still loading.
struct StopsSection: View {
    let stops: [PlainStopWithTime]
    let isLoading: Bool
    let color: Color
    let routeId: Int
    let vehicle: Vehicle?
    let stopRoutes: [Int: [ConnectingRoute]]
    let onSelectRoute: (Int) -> Void
    let onSelectStop: (PlainStopWithTime) -> Void

    var body: some View {
        if !stops.isEmpty {
            StopsTimeline(
                color: color,
                routeId: routeId,
                stops: stops,
                vehicle: vehicle,
                stopRoutes: stopRoutes,
                onSelectRoute: onSelectRoute,
                onSelectStop: onSelectStop
            )
        } else if isLoading {
            HStack {
                Text("Stops").dsSectionTitle()
                Spacer()
                ProgressView()
            }
        }
    }
}
