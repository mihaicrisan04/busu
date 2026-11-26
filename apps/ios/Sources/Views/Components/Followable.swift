import ActivityKit
import SwiftUI

extension View {
    /// Touch and hold to follow this bus to the station on the lock screen and in
    /// the Dynamic Island. Nothing to hold when Live Activities are off or the
    /// row has no live bus.
    func followable(arrival: StopArrival?, stopId: Int, stopName: String) -> some View {
        modifier(Followable(arrival: arrival, stopId: stopId, stopName: stopName))
    }
}

private struct Followable: ViewModifier {
    let arrival: StopArrival?
    let stopId: Int
    let stopName: String

    func body(content: Content) -> some View {
        if let arrival, ActivityAuthorizationInfo().areActivitiesEnabled {
            content.contextMenu {
                Button("Follow", systemImage: "bell") {
                    LiveActivityController.shared.follow(arrival: arrival, stopId: stopId, stopName: stopName)
                }
            }
        } else {
            content
        }
    }
}

extension TransitDataRepository {
    func stopName(_ stopId: Int) -> String {
        allStops.first { $0.stopId == stopId }?.stopName ?? ""
    }
}
