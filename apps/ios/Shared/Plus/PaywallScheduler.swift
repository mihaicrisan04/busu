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
    /// When this open started; set by `recordOpen`.
    var lastOpenAt: Date?
    /// When onboarding finished on this install. Nil for installs that
    /// onboarded before 1.3.
    var onboardedAt: Date?
}

/// Decides on launch whether the Busu+ sheet shows by itself (BUSU-16
/// decision 6). While the gift runs, only 10 days before it ends. After it:
/// on the first open for someone who was here for it (opened or onboarded
/// during it), once at launch for installs that came later, then at most
/// every 30 days and 4 times a year after 5+ opens. Never on the open in
/// which onboarding finished, never on a launch from a widget, notification
/// or deep link, never for someone who bought Busu+. Pure;
/// `PaywallHistoryStore` keeps the history.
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
        history.lastOpenAt = now
    }

    /// Onboarding finished during the current open.
    func recordOnboarded(_ history: inout PaywallHistory, now: Date) {
        history.onboardedAt = now
    }

    func next(_ history: PaywallHistory, access: PlusAccess, source: LaunchSource, onboarded: Bool, now: Date) -> PaywallTrigger? {
        guard source == .normal, onboarded, !access.hasPurchase, !onboardedThisOpen(history) else { return nil }

        guard now >= giftEndsAt else {
            let endingSoon = now >= giftEndsAt - Self.giftEndingLead
            return endingSoon && history.giftEndingShownAt == nil ? .giftEnding : nil
        }
        if wasHereForGift(history, now: now), history.giftEndedShownAt == nil {
            return .giftEnded
        }
        if history.launchShownAt == nil {
            return .launch
        }
        return periodicDue(history, now: now) ? .periodic : nil
    }

    /// The first open or the finished onboarding fell inside the gift. Either
    /// counts: an install that onboarded in the gift may not have recorded an
    /// open yet.
    private func wasHereForGift(_ history: PaywallHistory, now: Date) -> Bool {
        let arrived = [history.firstOpenAt, history.onboardedAt].compactMap { $0 }.min() ?? now
        return arrived < giftEndsAt
    }

    private func onboardedThisOpen(_ history: PaywallHistory) -> Bool {
        guard let onboardedAt = history.onboardedAt, let lastOpenAt = history.lastOpenAt else { return false }
        return onboardedAt >= lastOpenAt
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
        guard history.opensSinceShown >= Self.opensBetween else { return false }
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

    /// Loads, changes and saves the history in one go.
    static func update(
        _ defaults: UserDefaults = .standard,
        _ change: (inout PaywallHistory) -> Void
    ) {
        var history = load(defaults)
        change(&history)
        save(history, defaults)
    }
}
