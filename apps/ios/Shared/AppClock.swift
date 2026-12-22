import Foundation

/// The time the station and timetable screens go by: the real one, unless a
/// Debug render (`mise run ios:shots`) pins it to draw the same picture twice.
enum AppClock {
    #if DEBUG
        static var pinned: Date?
    #endif

    static var now: Date {
        at(.now)
    }

    /// `date`, as a `TimelineView` hands it over.
    static func at(_ date: Date) -> Date {
        #if DEBUG
            pinned ?? date
        #else
            date
        #endif
    }
}
