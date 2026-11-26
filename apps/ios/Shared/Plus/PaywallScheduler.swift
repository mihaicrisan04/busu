import Foundation

/// Why the Busu+ sheet is on screen; the `trigger` of `paywall_shown`.
enum PaywallTrigger: String, Codable, CaseIterable {
    case launch
    case whatsNew = "whats_new"
    case giftEnding = "gift_ending"
    case giftEnded = "gift_ended"
    case periodic
    case settings
    case widget
    /// following a bus or watching a station without Busu+, or an ended one tapped
    case liveActivity = "live"
    case cosmetic
    /// `busu://plus`
    case deepLink = "deep_link"
}

/// How the app was opened.
enum LaunchSource {
    case normal, widget, notification, deepLink
}

/// What the scheduler remembers between launches.
struct PaywallHistory: Codable, Equatable {
    /// The first launch this history saw, to tell gift users from installs
    /// that arrived after it.
    var firstOpenAt: Date?
    var launchShownAt: Date?
    var giftEndingShownAt: Date?
    var giftEndedShownAt: Date?
    /// Every sheet the scheduler put up, any trigger.
    var shownAt: [Date] = []
    var periodicShownAt: [Date] = []
    var opensSinceShown = 0
}

/// Decides on launch whether the Busu+ sheet shows by itself (BUSU-16
/// decision 6): once at launch, 10 days before the gift ends, on the first
/// open after it, then at most every 30 days and 4 times a year after 5+
/// opens. Never on a launch from a widget, notification or deep link, never
/// for someone who bought Busu+. Pure; `PaywallHistoryStore` keeps the history.
struct PaywallScheduler {
    static let giftEndingLead: TimeInterval = 10 * 86400
    static let minimumSpacing: TimeInterval = 30 * 86400
    static let periodicPerYear = 4
    static let opensBetween = 5

    var giftEndsAt: Date = Plus.giftEndsAt

    /// Counts an open; call once per launch, before `next`.
    func recordOpen(_ history: inout PaywallHistory, now: Date) {
        if history.firstOpenAt == nil {
            history.firstOpenAt = now
        }
        history.opensSinceShown += 1
    }

    func next(_ history: PaywallHistory, access: PlusAccess, source: LaunchSource, onboarded: Bool, now: Date) -> PaywallTrigger? {
        guard source == .normal, onboarded, !access.hasPurchase else { return nil }
        let wasHereForGift = (history.firstOpenAt ?? now) < giftEndsAt

        if now >= giftEndsAt {
            if wasHereForGift, history.giftEndedShownAt == nil {
                return .giftEnded
            }
        } else if now >= giftEndsAt - Self.giftEndingLead {
            if history.giftEndingShownAt == nil {
                return .giftEnding
            }
        }
        if history.launchShownAt == nil {
            return .launch
        }
        return periodicDue(history, now: now) ? .periodic : nil
    }

    func recordShown(_ trigger: PaywallTrigger, _ history: inout PaywallHistory, now: Date) {
        switch trigger {
        case .launch, .whatsNew: history.launchShownAt = now
        case .giftEnding: history.giftEndingShownAt = now
        case .giftEnded: history.giftEndedShownAt = now
        case .periodic: history.periodicShownAt.append(now)
        case .settings, .widget, .liveActivity, .cosmetic, .deepLink: return
        }
        // the gift sheets stand in for the launch one
        if history.launchShownAt == nil {
            history.launchShownAt = now
        }
        history.shownAt.append(now)
        history.opensSinceShown = 0
    }

    private func periodicDue(_ history: PaywallHistory, now: Date) -> Bool {
        guard now >= giftEndsAt, history.opensSinceShown >= Self.opensBetween else { return false }
        if let last = history.shownAt.max(), now.timeIntervalSince(last) < Self.minimumSpacing {
            return false
        }
        let yearAgo = now.addingTimeInterval(-365 * 86400)
        return history.periodicShownAt.filter { $0 > yearAgo }.count < Self.periodicPerYear
    }
}

/// The scheduler's history in `UserDefaults`.
enum PaywallHistoryStore {
    private static let key = "plus.paywallHistory"

    static func load(_ defaults: UserDefaults = .standard) -> PaywallHistory {
        defaults.data(forKey: key).flatMap { try? JSONDecoder().decode(PaywallHistory.self, from: $0) } ?? PaywallHistory()
    }

    static func save(_ history: PaywallHistory, _ defaults: UserDefaults = .standard) {
        if let data = try? JSONEncoder().encode(history) {
            defaults.set(data, forKey: key)
        }
    }
}
