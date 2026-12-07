import Foundation
import TipKit

/// The short tips that teach what riders don't find by themselves (BUSU-156).
/// One at a time and at most one an hour; each is gone for good once it was
/// closed or its action was done. Android keeps the same rules in `TipStore`.
enum AppTips {
    static let resetKey = "dev.resetTips"

    static func start() {
        #if DEBUG
            if UserDefaults.standard.bool(forKey: resetKey) {
                UserDefaults.standard.removeObject(forKey: resetKey)
                UserDefaults.standard.removeObject(forKey: lastBubbleKey)
                do {
                    try Tips.resetDatastore()
                    print("tips: datastore reset")
                } catch {
                    print("tips: reset failed, removing the store by hand: \(error)")
                    try? FileManager.default.removeItem(at: URL.applicationSupportDirectory.appending(path: ".tipkit"))
                }
            }
            // debug builds skip the hour between tips, so a run can see them all
            try? Tips.configure([.displayFrequency(.immediate)])
        #else
            try? Tips.configure([.displayFrequency(.hourly)])
        #endif
    }

    /// Busu opened from a widget, a Live Activity or a notification: the rider
    /// came for one thing, so no tip until the app is opened again.
    @Parameter(.transient) static var isQuietSession: Bool = false

    /// A line sheet with a live bus is up: the only place its marker shows a number.
    @Parameter(.transient) static var isBusSelected: Bool = false

    // MARK: - Bubbles

    // TipKit paces only the views it draws. The tips we draw ourselves
    // (`TipTurn`) keep the same pace here: one at a time, an hour apart.

    /// On screen this long, a tip counts as read.
    static let readTime: TimeInterval = 2

    private static let lastBubbleKey = "tips.lastBubbleAt"
    @MainActor private static var isBubbleUp = false

    private static var bubbleGap: TimeInterval {
        #if DEBUG
            0
        #else
            3600
        #endif
    }

    @MainActor static var mayShowBubble: Bool {
        guard !isBubbleUp else { return false }
        guard let last = UserDefaults.standard.object(forKey: lastBubbleKey) as? Date else { return true }
        return Date.now.timeIntervalSince(last) >= bubbleGap
    }

    /// True when the bubble asking may go up now; it then holds the turn until `bubbleWentDown`.
    @MainActor static func claimBubble() -> Bool {
        guard mayShowBubble else { return false }
        isBubbleUp = true
        UserDefaults.standard.set(Date.now, forKey: lastBubbleKey)
        return true
    }

    @MainActor static func bubbleWentDown() {
        isBubbleUp = false
    }

    /// What a rider did before tips existed counts too.
    static func riderAlreadyHas(favoriteLines: Bool, favoriteStations: Bool) {
        if favoriteLines {
            FavoriteTip().invalidate(reason: .actionPerformed)
        }
        if favoriteStations {
            StationsTip().invalidate(reason: .actionPerformed)
            if stationStarred.donations.isEmpty {
                stationStarred.sendDonation()
            }
        }
    }

    // MARK: - Events

    static let lineOpened = Tips.Event(id: "lineOpened")
    static let stationOpened = Tips.Event(id: "stationOpened")
    static let favoriteAdded = Tips.Event(id: "favoriteAdded")
    static let stationStarred = Tips.Event(id: "stationStarred")

    static func lineWasOpened() {
        lineOpened.sendDonation()
    }

    static func stationWasOpened() {
        stationOpened.sendDonation()
        StationsTip().invalidate(reason: .actionPerformed)
    }

    static func directionWasChanged() {
        DirectionTip().invalidate(reason: .actionPerformed)
    }

    static func favoriteWasAdded(station: Bool) {
        if station {
            stationStarred.sendDonation()
        }
        favoriteAdded.sendDonation()
        FavoriteTip().invalidate(reason: .actionPerformed)
    }
}

/// In the line sheet while a bus is selected: what the number on its marker counts.
struct PositionAgeTip: Tip {
    var title: Text {
        Text("How old this position is")
    }

    var message: Text? {
        Text("The time since the bus’s GPS last reported where it is. A short delay is normal. So you know how far it may have moved since.")
    }

    var rules: [Rule] {
        #Rule(AppTips.$isQuietSession) { !$0 }
        #Rule(AppTips.$isBusSelected) { $0 }
    }

    var options: [any TipOption] {
        MaxDisplayCount(1)
    }
}

/// On the map, for a rider who keeps opening lines and never a station.
struct StationsTip: Tip {
    var title: Text {
        Text("Stations open too")
    }

    var message: Text? {
        Text("Tap a station on the map to see which bus arrives next.")
    }

    var rules: [Rule] {
        #Rule(AppTips.$isQuietSession) { !$0 }
        #Rule(AppTips.lineOpened) { $0.donations.count >= 3 }
        #Rule(AppTips.stationOpened) { $0.donations.count == 0 }
    }

    var options: [any TipOption] {
        MaxDisplayCount(1)
    }
}

/// On the timetable's swap button, the first time a line shows it.
struct DirectionTip: Tip {
    var title: Text {
        Text("See the way back")
    }

    var message: Text? {
        Text("Swap direction to see its route and stops.")
    }

    var rules: [Rule] {
        #Rule(AppTips.$isQuietSession) { !$0 }
    }

    var options: [any TipOption] {
        MaxDisplayCount(1)
    }
}

/// On a line's star, from the second line opened.
struct FavoriteTip: Tip {
    var title: Text {
        Text("Add to favorites for quicker access.")
    }

    var rules: [Rule] {
        #Rule(AppTips.$isQuietSession) { !$0 }
        #Rule(AppTips.lineOpened) { $0.donations.count >= 2 }
        #Rule(AppTips.favoriteAdded) { $0.donations.count == 0 }
    }

    var options: [any TipOption] {
        MaxDisplayCount(1)
    }
}

/// Above the favourites, once a station is one of them.
struct WidgetTip: Tip {
    var title: Text {
        Text("Your station fits in a widget")
    }

    var message: Text? {
        Text("Add a Busu widget to your Home Screen and see arrivals without opening the app.")
    }

    var rules: [Rule] {
        #Rule(AppTips.$isQuietSession) { !$0 }
        #Rule(AppTips.stationStarred) { $0.donations.count >= 1 }
    }

    var options: [any TipOption] {
        MaxDisplayCount(1)
    }
}

/// On a station's menu while the station is on the Lock Screen.
struct LockScreenTip: Tip {
    var title: Text {
        Text("This station is on your Lock Screen")
    }

    var message: Text? {
        Text("Its arrivals stay there while you walk to it. Turn it off from this menu.")
    }

    var rules: [Rule] {
        #Rule(AppTips.$isQuietSession) { !$0 }
    }

    var options: [any TipOption] {
        MaxDisplayCount(1)
    }
}
