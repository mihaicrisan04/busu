import ActivityKit
import SwiftUI

extension View {
    /// Touch and hold to follow this bus to the station on the lock screen and in
    /// the Dynamic Island. Nothing to hold when Live Activities are off or the
    /// row has no live bus. Without Busu+ after the gift it's tagged, and opens it.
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
                Button {
                    LiveActivityController.shared.follow(arrival: arrival, stopId: stopId, stopName: stopName)
                } label: {
                    Label("Follow", systemImage: "bell")
                    PlusMenuTag(isShown: LiveActivityController.shared.isLocked)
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

/// "Busu+" under a menu item that opens the paywall instead of doing its thing
/// (BUSU-122). The brand isn't translated.
struct PlusMenuTag: View {
    let isShown: Bool

    var body: some View {
        if isShown {
            Text(verbatim: "Busu+")
        }
    }
}
