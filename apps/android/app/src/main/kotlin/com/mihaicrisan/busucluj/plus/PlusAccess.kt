package com.mihaicrisan.busucluj.plus

import com.mihaicrisan.busucluj.data.City
import com.mihaicrisan.busucluj.devtools.PlusDebug
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.transformLatest
import kotlinx.serialization.Serializable

/** Busu+ facts the app and its widgets share (BUSU-16, BUSU-59). */
object Plus {
    /**
     * Everyone has Busu+ through 8 March 2027: it ends at 9 March, 00:00 in Cluj.
     * Compiled in and shown, never remote. iOS and the backend's `PLUS.giftEndsAt`
     * hold the same moment.
     */
    val SHIPPING_GIFT_ENDS_AT: Instant = LocalDate.of(2027, 3, 9).atStartOfDay(City.zone).toInstant()

    /** Debug builds can move it from Settings → Developer. */
    val giftEndsAt: Instant get() = PlusDebug.giftEndsAt.value ?: SHIPPING_GIFT_ENDS_AT

    /**
     * The day a gift ending at [end] is last on, the one every gift date shows:
     * a gift ending at 00:00 on 9 March reads "until 8 March".
     */
    fun giftLastDay(end: Instant): Instant = end.minusSeconds(1)

    /** The RevenueCat entitlement every product unlocks. */
    const val ENTITLEMENT = "plus"

    /** Play's subscription center, on the Busu+ subscription. */
    fun manageSubscriptionUrl(packageName: String) =
        "https://play.google.com/store/account/subscriptions?sku=plus&package=$packageName"
}

@Serializable
enum class PlusPlan(val value: String) {
    MONTHLY("monthly"),
    YEARLY("yearly"),
    LIFETIME("lifetime"),
    ;

    companion object {
        /**
         * An active entitlement's plan: lifetime when it never [expires], otherwise
         * its Play base plan (`plus` on `yearly`), or the product id when the store
         * names no base plan (`plus:yearly`).
         */
        fun of(productId: String, basePlan: String?, expires: Boolean): PlusPlan = when {
            !expires -> LIFETIME
            (basePlan ?: productId).endsWith("yearly") -> YEARLY
            else -> MONTHLY
        }
    }
}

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

    /** A subscription that bills again when it runs out. */
    val renewsSubscription: Boolean get() = this is Subscribed && renews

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

/** How often a running app checks whether the gift has ended: the clock a long wait runs on stops while the phone sleeps. */
private val GIFT_END_CHECK: Duration = Duration.ofMinutes(1)

/**
 * Access as the entitlement, a forced debug state or a moved gift end change,
 * and again once the gift ends, so it flips at [Plus.giftEndsAt] while the app runs.
 */
@OptIn(ExperimentalCoroutinesApi::class)
fun plusAccess(
    entitlement: Flow<PlusEntitlement?>,
    forced: Flow<PlusForced?>,
    giftEndsAt: Flow<Instant>,
    clock: () -> Instant = Instant::now,
): Flow<PlusAccess> = combine(entitlement, forced, giftEndsAt, ::Triple)
    .transformLatest { (entitlement, forced, giftEnd) ->
        fun read() = clock().let { forced?.access(it) ?: PlusAccess.of(entitlement, it, giftEnd) }
        emit(read())
        while (clock() < giftEnd) delay(minOf(Duration.between(clock(), giftEnd), GIFT_END_CHECK).toMillis().coerceAtLeast(1))
        emit(read())
    }
    .distinctUntilChanged()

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
