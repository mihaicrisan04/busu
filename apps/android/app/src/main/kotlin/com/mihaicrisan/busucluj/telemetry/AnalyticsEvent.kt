package com.mihaicrisan.busucluj.telemetry

import com.mihaicrisan.busucluj.plus.PaywallTrigger
import com.mihaicrisan.busucluj.plus.PlusPlan

private fun purchase(plan: PlusPlan, duringGift: Boolean) = mapOf("plan" to plan.value, "during_gift" to duringGift)

/**
 * Every product event the app sends, named and shaped exactly like iOS so both
 * platforms land in the same PostHog funnels. Lifecycle events (installed,
 * opened, backgrounded) come from PostHog's autocapture and aren't listed here.
 */
sealed class AnalyticsEvent(val name: String, val properties: Map<String, Any> = emptyMap()) {
    class OnboardingCompleted(locationGranted: Boolean) :
        AnalyticsEvent("onboarding_completed", mapOf("location_granted" to locationGranted))

    class TabViewed(tab: String) : AnalyticsEvent("tab_viewed", mapOf("tab" to tab))

    class LineViewed(line: String, from: LineViewOrigin, liveBus: Boolean) :
        AnalyticsEvent("line_viewed", mapOf("line" to line, "from" to from.value, "live_bus" to liveBus))

    class StopViewed(from: StopViewOrigin) : AnalyticsEvent("stop_viewed", mapOf("from" to from.value))

    class SearchLineSelected(query: String, line: String) :
        AnalyticsEvent("search_line_selected", mapOf("query" to query, "line" to line))

    class SearchNoResults(query: String) : AnalyticsEvent("search_no_results", mapOf("query" to query))

    class FavoriteAdded(line: String) : AnalyticsEvent("favorite_added", mapOf("line" to line))

    class FavoriteRemoved(line: String) : AnalyticsEvent("favorite_removed", mapOf("line" to line))

    class BuyTicketTapped(method: TicketMethod, line: String) :
        AnalyticsEvent("buy_ticket_tapped", mapOf("method" to method.value, "line" to line))

    class FridayReminderToggled(enabled: Boolean) :
        AnalyticsEvent("friday_reminder_toggled", mapOf("enabled" to enabled))

    data object FridayReminderOpened : AnalyticsEvent("friday_reminder_opened")

    class SettingChanged(setting: String, value: String) :
        AnalyticsEvent("setting_changed", mapOf("setting" to setting, "value" to value))

    data object FeedbackTapped : AnalyticsEvent("feedback_tapped")

    class WhatsNewShown(from: String, to: String, variant: String, items: Int, source: String) :
        AnalyticsEvent("whats_new_shown", mapOf("from" to from, "to" to to, "variant" to variant, "items" to items, "source" to source))

    /** [index] from 1; [item] the graphic id, or "legacy"; [auto] when autoplay turned to it rather than the reader. */
    class WhatsNewItemViewed(version: String, index: Int, item: String, auto: Boolean) :
        AnalyticsEvent("whats_new_item_viewed", mapOf("version" to version, "index" to index, "item" to item, "auto" to auto))

    class WhatsNewActionTapped(version: String, action: String) :
        AnalyticsEvent("whats_new_action_tapped", mapOf("version" to version, "action" to action))

    /** [lastIndex] from 1: the furthest item reached. */
    class WhatsNewDismissed(version: String, lastIndex: Int, finished: Boolean) :
        AnalyticsEvent("whats_new_dismissed", mapOf("version" to version, "last_index" to lastIndex, "finished" to finished))

    class WhatsNewChangelogOpened(version: String) :
        AnalyticsEvent("whats_new_changelog_opened", mapOf("version" to version))

    // Busu+ funnel (BUSU-57/59); renewals, cancellations and refunds come from RevenueCat's PostHog integration
    class PaywallShown(trigger: PaywallTrigger) : AnalyticsEvent("paywall_shown", mapOf("trigger" to trigger.value))

    class PaywallDismissed(seconds: Int) : AnalyticsEvent("paywall_dismissed", mapOf("seconds" to seconds))

    class PlanSelected(plan: PlusPlan) : AnalyticsEvent("plan_selected", mapOf("plan" to plan.value))

    class PurchaseStarted(plan: PlusPlan, duringGift: Boolean) : AnalyticsEvent("purchase_started", purchase(plan, duringGift))

    class PurchaseCompleted(plan: PlusPlan, duringGift: Boolean) : AnalyticsEvent("purchase_completed", purchase(plan, duringGift))

    class PurchaseFailed(plan: PlusPlan, duringGift: Boolean) : AnalyticsEvent("purchase_failed", purchase(plan, duringGift))

    class PurchaseCancelled(plan: PlusPlan, duringGift: Boolean) : AnalyticsEvent("purchase_cancelled", purchase(plan, duringGift))

    data object RestoreTapped : AnalyticsEvent("restore_tapped")

    data object RestoreSucceeded : AnalyticsEvent("restore_succeeded")

    data object ManageSubscriptionOpened : AnalyticsEvent("manage_subscription_opened")

    data object LockedWidgetTapped : AnalyticsEvent("locked_widget_tapped")

    /** How a line got on the map's sheet: a bus, a station's row or a
     *  connection on the map, or a pick in Schedules or Search. */
    enum class LineViewOrigin(val value: String) { Map("map"), Schedules("schedules"), Search("search") }

    /** [MapLineStop] is a stop on the open line, from its label on the map; [LiveActivity] the live notification, named like iOS's. */
    enum class StopViewOrigin(val value: String) {
        Line("line"),
        MapStation("map_station"),
        MapLineStop("map_line_stop"),
        Favorites("favorites"),
        Search("search"),
        Widget("widget"),
        LiveActivity("live_activity"),
    }

    enum class TicketMethod(val value: String) { Sms("sms"), Pay24("24pay") }
}
