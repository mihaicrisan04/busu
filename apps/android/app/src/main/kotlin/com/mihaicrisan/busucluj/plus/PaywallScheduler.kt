package com.mihaicrisan.busucluj.plus

import java.time.Duration
import java.time.Instant
import kotlinx.serialization.Serializable

/** Why the Busu+ sheet is on screen; the `trigger` of `paywall_shown`. */
enum class PaywallTrigger(val value: String) {
    LAUNCH("launch"),
    WHATS_NEW("whats_new"),
    GIFT_ENDING("gift_ending"),
    GIFT_ENDED("gift_ended"),
    PERIODIC("periodic"),
    SETTINGS("settings"),
    /** A locked widget. */
    WIDGET("widget"),

    /** A way to start the lock screen notification, or the notification that ended when the gift did. */
    LIVE("live"),
    COSMETIC("cosmetic"),
    DEEP_LINK("deep_link"),
}

/** How the app was opened. */
enum class LaunchSource { NORMAL, WIDGET, NOTIFICATION, DEEP_LINK }

/** What the scheduler remembers between launches, epoch millis. */
@Serializable
data class PaywallHistory(
    /** The first launch this history saw, to tell gift users from installs that arrived after it. */
    val firstOpenAt: Long? = null,
    val launchShownAt: Long? = null,
    val giftEndingShownAt: Long? = null,
    val giftEndedShownAt: Long? = null,
    /** Every sheet the scheduler put up, any trigger. */
    val shownAt: List<Long> = emptyList(),
    val periodicShownAt: List<Long> = emptyList(),
    val opensSinceShown: Int = 0,
    /** When this open started; set by [PaywallScheduler.recordOpen]. */
    val lastOpenAt: Long? = null,
    /** When onboarding finished on this install; null for installs that onboarded before 1.3. */
    val onboardedAt: Long? = null,
)

/** When the Busu+ sheet shows by itself (BUSU-16 decision 6): pure, the same rules and tests as iOS. */
class PaywallScheduler(private val giftEndsAt: Instant = Plus.giftEndsAt) {
    /** Counts an open; call once per launch, before [next]. */
    fun recordOpen(history: PaywallHistory, now: Instant): PaywallHistory = history.copy(
        firstOpenAt = history.firstOpenAt ?: now.toEpochMilli(),
        opensSinceShown = history.opensSinceShown + 1,
        lastOpenAt = now.toEpochMilli(),
    )

    /** Onboarding finished during the current open. */
    fun recordOnboarded(history: PaywallHistory, now: Instant): PaywallHistory = history.copy(onboardedAt = now.toEpochMilli())

    fun next(history: PaywallHistory, access: PlusAccess, source: LaunchSource, onboarded: Boolean, now: Instant): PaywallTrigger? {
        if (source != LaunchSource.NORMAL || !onboarded || access.hasPurchase || onboardedThisOpen(history)) return null
        if (now < giftEndsAt) {
            val endingSoon = now >= giftEndsAt - GIFT_ENDING_LEAD
            return if (endingSoon && history.giftEndingShownAt == null) PaywallTrigger.GIFT_ENDING else null
        }
        if (wasHereForGift(history, now) && history.giftEndedShownAt == null) return PaywallTrigger.GIFT_ENDED
        if (history.launchShownAt == null) return PaywallTrigger.LAUNCH
        return if (periodicDue(history, now)) PaywallTrigger.PERIODIC else null
    }

    /** The first open or the finished onboarding fell inside the gift; an install that onboarded in it may have no open recorded yet. */
    private fun wasHereForGift(history: PaywallHistory, now: Instant): Boolean {
        val arrived = listOfNotNull(history.firstOpenAt, history.onboardedAt).minOrNull() ?: now.toEpochMilli()
        return Instant.ofEpochMilli(arrived) < giftEndsAt
    }

    private fun onboardedThisOpen(history: PaywallHistory): Boolean {
        val onboardedAt = history.onboardedAt ?: return false
        val lastOpenAt = history.lastOpenAt ?: return false
        return onboardedAt >= lastOpenAt
    }

    fun recordShown(trigger: PaywallTrigger, history: PaywallHistory, now: Instant): PaywallHistory {
        val at = now.toEpochMilli()
        val marked = when (trigger) {
            PaywallTrigger.LAUNCH, PaywallTrigger.WHATS_NEW -> history.copy(launchShownAt = at)
            PaywallTrigger.GIFT_ENDING -> history.copy(giftEndingShownAt = at)
            PaywallTrigger.GIFT_ENDED -> history.copy(giftEndedShownAt = at)
            PaywallTrigger.PERIODIC -> history.copy(periodicShownAt = history.periodicShownAt + at)
            PaywallTrigger.SETTINGS, PaywallTrigger.WIDGET, PaywallTrigger.LIVE, PaywallTrigger.COSMETIC, PaywallTrigger.DEEP_LINK ->
                return history
        }
        // the gift sheets stand in for the launch one
        return marked.copy(
            launchShownAt = marked.launchShownAt ?: at,
            shownAt = history.shownAt + at,
            opensSinceShown = 0,
        )
    }

    private fun periodicDue(history: PaywallHistory, now: Instant): Boolean {
        if (history.opensSinceShown < OPENS_BETWEEN) return false
        val last = history.shownAt.maxOrNull()?.let(Instant::ofEpochMilli)
        if (last != null && Duration.between(last, now) < MINIMUM_SPACING) return false
        val yearAgo = (now - Duration.ofDays(365)).toEpochMilli()
        return history.periodicShownAt.count { it > yearAgo } < PERIODIC_PER_YEAR
    }

    companion object {
        val GIFT_ENDING_LEAD: Duration = Duration.ofDays(10)
        val MINIMUM_SPACING: Duration = Duration.ofDays(30)
        const val PERIODIC_PER_YEAR = 4
        const val OPENS_BETWEEN = 5
    }
}
