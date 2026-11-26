import SwiftUI
import WidgetKit

extension DynamicIsland {
    /// A Live Activity that ended with Busu+: the lock alone when compact.
    static func locked(title: String) -> DynamicIsland {
        DynamicIsland {
            DynamicIslandExpandedRegion(.bottom) {
                LockedBoard(title: title, message: .liveLocked, size: .activity)
            }
        } compactLeading: {
            SadLock().frame(width: 18, height: 18)
        } compactTrailing: {
            EmptyView()
        } minimal: {
            SadLock().frame(width: 18, height: 18)
        }
        .widgetURL(LockedActivity.url)
    }
}
