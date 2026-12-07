import SwiftUI

/// The map's top-centre pill slot, between the settings button and the compass
/// column. "Loading buses…" until the first tick, "Buses are asleep" at night,
/// "Can't reach the server" when offline, and empty while buses run — except
/// on a Friday's first map visit, when the Vinerea Verde pill takes it once
/// the live status clears. A station just put on the Lock Screen goes before
/// all of them.
struct MapStatusSlot: View {
    let isMapVisible: Bool

    @Environment(TransitDataRepository.self) private var repository
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var firstDeparture: Departure?
    private let announcement = VinereaVerdeAnnouncement.shared
    private let lockScreen = LockScreenAnnouncement.shared

    var body: some View {
        let _: Void = RenderProbe.hit("MapStatusSlot")
        // re-resolves on its own so the loading grace and service hours lapse
        // even while no vehicle tick arrives
        TimelineView(.periodic(from: .now, by: 15)) { context in
            let status = repository.liveStatus(at: context.date)
            ZStack {
                if let station = lockScreen.shown {
                    LockScreenPill(
                        stationName: station.stopName,
                        onTurnOff: {
                            LiveActivityController.shared.stopWatching()
                            lockScreen.dismiss()
                        },
                        onDismiss: { lockScreen.dismiss() }
                    )
                    // another station starts its own count
                    .id(station.stopId)
                    .transition(pillTransition)
                } else if announcement.isShowing {
                    VinereaVerdePill { announcement.dismiss() }
                        .transition(pillTransition)
                } else if status != .running {
                    LiveStatusPillLabel(status: status, firstDeparture: firstDeparture)
                        .transition(pillTransition)
                }
            }
            .animation(DS.Motion.snappy, value: status)
            .animation(DS.Motion.snappy, value: announcement.isShowing)
            .animation(DS.Motion.snappy, value: lockScreen.shown?.stopId)
            .task(id: status) {
                if status == .asleep {
                    firstDeparture = await repository.firstMorningDeparture()
                }
            }
            .onChange(of: AnnouncementCheck(
                date: context.date,
                status: status,
                isMapVisible: isMapVisible,
                isRequested: announcement.isRequested
            ), initial: true) { _, check in
                announcement.update(now: check.date, status: check.status, isMapVisible: check.isMapVisible)
            }
        }
    }

    private var pillTransition: AnyTransition {
        reduceMotion ? .opacity : .opacity.combined(with: .move(edge: .top))
    }
}

private struct AnnouncementCheck: Equatable {
    let date: Date
    let status: LiveStatus
    let isMapVisible: Bool
    let isRequested: Bool
}
