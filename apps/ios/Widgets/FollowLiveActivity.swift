import ActivityKit
import SwiftUI
import WidgetKit

/// A followed bus on the lock screen and in the Dynamic Island: the line, where
/// it's headed and the minutes until it reaches the station. Locked once
/// Busu+ ends (`LockableContent`).
struct FollowLiveActivity: Widget {
    var body: some WidgetConfiguration {
        ActivityConfiguration(for: FollowAttributes.self) { context in
            if context.state.showsLocked(isStale: context.isStale) {
                LockedActivity(title: context.attributes.lockedTitle)
                    .widgetURL(LockedActivity.url(.lockScreen))
            } else {
                FollowLockScreen(attributes: context.attributes, state: context.state, isStale: context.isStale)
                    .widgetURL(StationLink.url(stopId: context.attributes.stopId, from: .liveActivity))
            }
        } dynamicIsland: { context in
            if context.state.showsLocked(isStale: context.isStale) {
                return DynamicIsland.locked(title: context.attributes.lockedTitle, page: .lockScreen)
            }
            return DynamicIsland {
                DynamicIslandExpandedRegion(.leading) {
                    LineNumberText(following: context.attributes, size: 34)
                        .padding(.leading, 4)
                }
                DynamicIslandExpandedRegion(.trailing) {
                    FollowMinutes(state: context.state, isStale: context.isStale)
                        .font(.system(size: 22, weight: .heavy, design: .rounded))
                        .padding(.trailing, 4)
                }
                DynamicIslandExpandedRegion(.bottom) {
                    VStack(alignment: .leading, spacing: 2) {
                        Text(verbatim: context.attributes.headsign)
                            .font(.system(size: 17, weight: .bold, design: .rounded))
                            .lineLimit(1)
                        if context.isStale {
                            UpdatedAtText(date: context.state.updatedAt.date)
                        }
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .padding(.horizontal, 4)
                }
            } compactLeading: {
                LineNumberText(following: context.attributes, size: 16)
            } compactTrailing: {
                FollowMinutes(state: context.state, isStale: context.isStale)
                    .font(.system(size: 14, weight: .heavy, design: .rounded))
                    .frame(maxWidth: 64)
            } minimal: {
                LineNumberText(following: context.attributes, size: 15)
            }
            .widgetURL(StationLink.url(stopId: context.attributes.stopId, from: .liveActivity))
        }
    }
}
