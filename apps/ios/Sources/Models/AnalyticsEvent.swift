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
    case whatsNewShown(from: String, to: String, hero: String)
    case whatsNewDismissed(version: String)
    case whatsNewChangelogOpened(version: String)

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
        case favorites
        case search
        /// a station widget or Live Activity
        case widget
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
        case .whatsNewDismissed: "whats_new_dismissed"
        case .whatsNewChangelogOpened: "whats_new_changelog_opened"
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
        case let .whatsNewShown(from, to, hero):
            ["from": from, "to": to, "hero": hero]
        case let .whatsNewDismissed(version), let .whatsNewChangelogOpened(version):
            ["version": version]
        case .fridayReminderOpened, .feedbackTapped:
            [:]
        }
    }
}
