import Foundation

/// How long live data is trusted, by the station widget and the Live Activities.
/// Android keeps the same numbers (`StationBoard.kt`).
enum Freshness {
    /// Live minutes count down only while the bus was seen this recently.
    static let countdown: TimeInterval = 2 * 60
    /// Past this, a live bus is forgotten and its line falls back on the timetable.
    static let estimate: TimeInterval = 10 * 60
    /// A Live Activity without an update this long goes stale. It ages from the
    /// update, not from when the bus was seen, so it allows a minute more than
    /// `countdown` for the sync and push in between. The backend uses the same.
    static let activity: TimeInterval = 3 * 60
    /// The app re-sends an unchanged Live Activity this often while it runs, so
    /// it doesn't go stale for nothing.
    static let activityRefresh = activity - 60

    static func activityStaleDate(updatedAt: Double) -> Date {
        Date(timeIntervalSince1970: updatedAt + activity)
    }
}
