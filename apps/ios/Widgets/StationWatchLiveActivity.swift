import ActivityKit
import SwiftUI
import WidgetKit

/// A watched station on the lock screen and in the Dynamic Island: its next
/// three lines, live minutes counting down on their own, timetable passes as
/// clock times. Once stale it says when it was last updated and shows clock
/// times only. Locked once Busu+ ends (`LockableContent`).
struct StationWatchLiveActivity: Widget {
    var body: some WidgetConfiguration {
        ActivityConfiguration(for: StationWatchAttributes.self) { context in
            if context.state.showsLocked(isStale: context.isStale) {
                LockedActivity(title: context.attributes.stopName)
                    .widgetURL(LockedActivity.url(.stationWatch))
            } else {
                StationWatchBoard(attributes: context.attributes, state: context.state, isStale: context.isStale)
                    .padding(.horizontal, 20)
                    .padding(.vertical, 16)
                    .widgetURL(StationLink.url(stopId: context.attributes.stopId, from: .liveActivity))
            }
        } dynamicIsland: { context in
            if context.state.showsLocked(isStale: context.isStale) {
                return DynamicIsland.locked(title: context.attributes.stopName, page: .stationWatch)
            }
            return DynamicIsland {
                DynamicIslandExpandedRegion(.bottom) {
                    StationWatchBoard(
                        attributes: context.attributes,
                        state: context.state,
                        isStale: context.isStale,
                        numberSize: 24,
                        timeSize: 14
                    )
                    .padding(.horizontal, 4)
                }
            } compactLeading: {
                if let row = context.state.board(at: .now, isStale: context.isStale).first {
                    LineNumberText(line: row.line, routeType: row.routeType, tone: context.attributes.tone, size: 16)
                }
            } compactTrailing: {
                if let row = context.state.board(at: .now, isStale: context.isStale).first {
                    StationTimeText(row: row, tone: context.attributes.tone)
                        .font(.system(size: 14, weight: .heavy, design: .rounded))
                        .frame(maxWidth: 64)
                }
            } minimal: {
                if let row = context.state.board(at: .now, isStale: context.isStale).first {
                    LineNumberText(line: row.line, routeType: row.routeType, tone: context.attributes.tone, size: 15)
                } else {
                    Image(systemName: "bus.fill")
                }
            }
            .widgetURL(StationLink.url(stopId: context.attributes.stopId, from: .liveActivity))
        }
    }
}
