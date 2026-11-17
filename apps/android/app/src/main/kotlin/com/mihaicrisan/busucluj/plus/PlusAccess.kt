package com.mihaicrisan.busucluj.plus

import com.mihaicrisan.busucluj.devtools.PlusDebug
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.serialization.Serializable

/** Busu+ facts the app and its widgets share (BUSU-16, BUSU-59). */
object Plus {
    /**
     * Everyone has Busu+ until this moment, 00:00 Europe/Bucharest. Compiled in
     * and shown, never remote. Placeholder until the BUSU-16 review gate; iOS and
     * the backend's `PLUS.giftEndsAt` hold the same date.
     */
    val SHIPPING_GIFT_ENDS_AT: Instant = LocalDate.of(2027, 3, 8).atStartOfDay(ZoneId.of("Europe/Bucharest")).toInstant()

    /** Debug builds can move it from Settings → Developer. */
    val giftEndsAt: Instant get() = PlusDebug.giftEndsAt.value ?: SHIPPING_GIFT_ENDS_AT

    /** The RevenueCat entitlement every product unlocks. */
    const val ENTITLEMENT = "plus"

    /** Play's subscription center, on the Busu+ subscription. */
    fun manageSubscriptionUrl(packageName: String) =
        "https://play.google.com/store/account/subscriptions?sku=plus&package=$packageName"
}

@Serializable
enum class PlusPlan(val value: String) { MONTHLY("monthly"), YEARLY("yearly"), LIFETIME("lifetime") }

/** What the store says someone bought, without any store SDK types. */
@Serializable
data class PlusEntitlement(
    val plan: PlusPlan,
    /** When access ends in epoch millis, the store's grace period included. Null for lifetime. */
    val expiresAtMillis: Long?,
    val willRenew: Boolean,
    val billingIssue: Boolean,
)

/** Who has Busu+ right now. Pure: same rules and test cases as iOS. */
sealed interface PlusAccess {
    data object Lifetime : PlusAccess

    data class Subscribed(val plan: PlusPlan, val until: Instant?, val renews: Boolean, val inGrace: Boolean) : PlusAccess

    data class Gift(val until: Instant) : PlusAccess

    data object Free : PlusAccess

    /** Busu+ features are on. */
    val isEntitled: Boolean get() = this != Free

    /** Paid for, gift or not: paywalls stay away. */
    val hasPurchase: Boolean get() = this is Lifetime || this is Subscribed

    /** The `plus_access` analytics value: free, gift, monthly, yearly or lifetime. */
    val analyticsValue: String
        get() = when (this) {
            Lifetime -> PlusPlan.LIFETIME.value
            is Subscribed -> plan.value
            is Gift -> "gift"
            Free -> "free"
        }

    companion object {
        /** A purchase shows through the gift; a lapsed one falls back to it. */
        fun of(entitlement: PlusEntitlement?, now: Instant = Instant.now(), giftEndsAt: Instant = Plus.giftEndsAt): PlusAccess {
            val until = entitlement?.expiresAtMillis?.let(Instant::ofEpochMilli)
            return when {
                entitlement?.plan == PlusPlan.LIFETIME -> Lifetime
                entitlement != null && (until == null || until > now) ->
                    Subscribed(entitlement.plan, until, entitlement.willRenew, entitlement.billingIssue)
                now < giftEndsAt -> Gift(giftEndsAt)
                else -> Free
            }
        }
    }
}

/** The access states Settings → Developer → Busu+ can force in debug builds. */
enum class PlusForced(val label: String) {
    FREE("Free"),
    GIFT("Gift"),
    MONTHLY("Monthly"),
    YEARLY("Yearly"),
    LIFETIME("Lifetime"),
    BILLING_ISSUE("Billing issue"),
    ;

    fun access(now: Instant = Instant.now()): PlusAccess {
        val inAMonth = now + Duration.ofDays(30)
        return when (this) {
            FREE -> PlusAccess.Free
            GIFT -> PlusAccess.Gift(Plus.giftEndsAt)
            MONTHLY -> PlusAccess.Subscribed(PlusPlan.MONTHLY, inAMonth, renews = true, inGrace = false)
            YEARLY -> PlusAccess.Subscribed(PlusPlan.YEARLY, inAMonth, renews = true, inGrace = false)
            LIFETIME -> PlusAccess.Lifetime
            BILLING_ISSUE -> PlusAccess.Subscribed(PlusPlan.YEARLY, inAMonth, renews = false, inGrace = true)
        }
    }
}
