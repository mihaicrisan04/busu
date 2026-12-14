import Foundation

/// Every product event the app sends. Lifecycle events (installed, opened,
/// backgrounded) come from PostHog's autocapture and aren't listed here.
enum AnalyticsEvent {
    case onboardingCompleted(locationGranted: Bool)
    case tabViewed(AppTab)
    case lineViewed(line: String, from: LineViewOrigin, liveBus: Bool)
    case stopViewed(from: StopViewOrigin)
    case searchLineSelected(query: String, line: String)
    case searchNoResults(query: String)
    case favoriteAdded(line: String)
    case favoriteRemoved(line: String)
    case buyTicketTapped(method: TicketMethod, line: String)
    case fridayReminderToggled(enabled: Bool)
    case fridayReminderOpened
    case settingChanged(name: String, value: String)
    case feedbackTapped
    case whatsNewShown(from: String, to: String, variant: String, items: Int, source: WhatsNewSource)
    /// `index` from 1; `item` the graphic id, or "legacy"; `auto` when the
    /// fill turned the page, not the reader.
    case whatsNewItemViewed(version: String, index: Int, item: String, auto: Bool)
    case whatsNewActionTapped(version: String, action: String)
    /// `lastIndex` from 1: the furthest item reached.
    case whatsNewDismissed(version: String, lastIndex: Int, finished: Bool)
    case whatsNewChangelogOpened(version: String)
    // Busu+ funnel (BUSU-57); renewals, cancellations and refunds come from
    // RevenueCat's PostHog integration
    case paywallShown(trigger: PaywallTrigger)
    case paywallDismissed(seconds: Int)
    case planSelected(plan: PlusPlan)
    case purchaseStarted(plan: PlusPlan, duringGift: Bool)
    case purchaseCompleted(plan: PlusPlan, duringGift: Bool)
    case purchaseFailed(plan: PlusPlan, duringGift: Bool)
    case purchaseCancelled(plan: PlusPlan, duringGift: Bool)
    case restoreTapped
    case restoreSucceeded
    case manageSubscriptionOpened
    case lockedWidgetTapped

    /// How a line got on the map's sheet: a bus, a station's row or a
    /// connection on the map, or a pick in Schedules or Search.
    enum LineViewOrigin: String {
        case map
        case schedules
        case search
    }

    enum StopViewOrigin: String {
        case line
        case mapStation = "map_station"
        /// a stop on the open line, from its label on the map
        case mapLineStop = "map_line_stop"
        case favorites
        case search
        case widget
        case liveActivity = "live_activity"

        init(_ opener: StationLink.Opener) {
            switch opener {
            case .widget: self = .widget
            case .liveActivity: self = .liveActivity
            }
        }
    }

    enum TicketMethod: String {
        case sms
        case pay24 = "24pay"
    }

    var name: String {
        switch self {
        case .onboardingCompleted: "onboarding_completed"
        case .tabViewed: "tab_viewed"
        case .lineViewed: "line_viewed"
        case .stopViewed: "stop_viewed"
        case .searchLineSelected: "search_line_selected"
        case .searchNoResults: "search_no_results"
        case .favoriteAdded: "favorite_added"
        case .favoriteRemoved: "favorite_removed"
        case .buyTicketTapped: "buy_ticket_tapped"
        case .fridayReminderToggled: "friday_reminder_toggled"
        case .fridayReminderOpened: "friday_reminder_opened"
        case .settingChanged: "setting_changed"
        case .feedbackTapped: "feedback_tapped"
        case .whatsNewShown: "whats_new_shown"
        case .whatsNewItemViewed: "whats_new_item_viewed"
        case .whatsNewActionTapped: "whats_new_action_tapped"
        case .whatsNewDismissed: "whats_new_dismissed"
        case .whatsNewChangelogOpened: "whats_new_changelog_opened"
        case .paywallShown: "paywall_shown"
        case .paywallDismissed: "paywall_dismissed"
        case .planSelected: "plan_selected"
        case .purchaseStarted: "purchase_started"
        case .purchaseCompleted: "purchase_completed"
        case .purchaseFailed: "purchase_failed"
        case .purchaseCancelled: "purchase_cancelled"
        case .restoreTapped: "restore_tapped"
        case .restoreSucceeded: "restore_succeeded"
        case .manageSubscriptionOpened: "manage_subscription_opened"
        case .lockedWidgetTapped: "locked_widget_tapped"
        }
    }

    var properties: [String: Any] {
        switch self {
        case let .onboardingCompleted(locationGranted):
            ["location_granted": locationGranted]
        case let .tabViewed(tab):
            ["tab": tab.rawValue]
        case let .lineViewed(line, from, liveBus):
            ["line": line, "from": from.rawValue, "live_bus": liveBus]
        case let .stopViewed(from):
            ["from": from.rawValue]
        case let .searchLineSelected(query, line):
            ["query": query, "line": line]
        case let .searchNoResults(query):
            ["query": query]
        case let .favoriteAdded(line), let .favoriteRemoved(line):
            ["line": line]
        case let .buyTicketTapped(method, line):
            ["method": method.rawValue, "line": line]
        case let .fridayReminderToggled(enabled):
            ["enabled": enabled]
        case let .settingChanged(name, value):
            ["setting": name, "value": value]
        case let .whatsNewShown(from, to, variant, items, source):
            ["from": from, "to": to, "variant": variant, "items": items, "source": source.rawValue]
        case let .whatsNewItemViewed(version, index, item, auto):
            ["version": version, "index": index, "item": item, "auto": auto]
        case let .whatsNewActionTapped(version, action):
            ["version": version, "action": action]
        case let .whatsNewDismissed(version, lastIndex, finished):
            ["version": version, "last_index": lastIndex, "finished": finished]
        case let .whatsNewChangelogOpened(version):
            ["version": version]
        case let .paywallShown(trigger):
            ["trigger": trigger.rawValue]
        case let .paywallDismissed(seconds):
            ["seconds": seconds]
        case let .planSelected(plan):
            ["plan": plan.rawValue]
        case let .purchaseStarted(plan, duringGift), let .purchaseCompleted(plan, duringGift),
             let .purchaseFailed(plan, duringGift), let .purchaseCancelled(plan, duringGift):
            ["plan": plan.rawValue, "during_gift": duringGift]
        case .fridayReminderOpened, .feedbackTapped, .restoreTapped, .restoreSucceeded,
             .manageSubscriptionOpened, .lockedWidgetTapped:
            [:]
        }
    }
}
