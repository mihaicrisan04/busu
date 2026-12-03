package com.mihaicrisan.busucluj.plus

import android.app.Activity
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.mihaicrisan.busucluj.plus.PlusPurchases.PurchaseOutcome
import com.mihaicrisan.busucluj.plus.PlusPurchases.RestoreOutcome
import com.mihaicrisan.busucluj.telemetry.AnalyticsEvent
import com.mihaicrisan.busucluj.telemetry.Telemetry
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** What the paywall is doing: showing plans, buying one, or saying thanks. */
sealed interface PaywallPhase {
    data object Plans : PaywallPhase

    data class Purchasing(val plan: PlusPlan) : PaywallPhase

    /** [endsRenewal]: Lifetime bought over a renewing subscription, whose renewal the backend cancels (BUSU-59). */
    data class Thanks(val plan: PlusPlan, val endsRenewal: Boolean = false) : PaywallPhase
}

enum class PaywallNotice { PURCHASE_FAILED, PURCHASE_PENDING, RESTORED, NOTHING_TO_RESTORE, RESTORE_FAILED }

/**
 * One showing of the Busu+ paywall: its phase, purchase and restore. It lives in
 * [PlusPaywallPresenter] and works in the app's [scope], so a purchase finishes
 * and says thanks even when the screen is rebuilt under it.
 */
@Stable
class PlusPaywallModel(
    private val purchases: PlusPurchases,
    private val scope: CoroutineScope,
    val trigger: PaywallTrigger,
    /** The plan card the paywall opens on. */
    val openingPlan: PlusPlan = PlusPlan.YEARLY,
    /** The hero slide it opens on: the one about what was tapped. */
    val openingSlide: PlusSlide = PlusSlide.STATION,
    phase: PaywallPhase = PaywallPhase.Plans,
    private val giftEnd: (PlusAccess) -> Instant? = { (it as? PlusAccess.Gift)?.until },
) {
    var phase by mutableStateOf(phase)
        private set
    var notice by mutableStateOf<PaywallNotice?>(null)
    var isRestoring by mutableStateOf(false)
        private set
    private val shownAt = Instant.now()

    val isPurchasing: Boolean get() = phase is PaywallPhase.Purchasing

    /** A purchase or a restore is on its way: nothing else starts and the paywall stays up. */
    val isBusy: Boolean get() = isPurchasing || isRestoring

    val secondsShown: Int get() = Duration.between(shownAt, Instant.now()).seconds.toInt()

    /** The launch gift's last day while it's on, for the chip and the line under the plans. */
    fun giftLastDay(access: PlusAccess): Instant? = giftEnd(access)?.let(Plus::giftLastDay)

    fun selected(plan: PlusPlan) {
        Telemetry.track(AnalyticsEvent.PlanSelected(plan))
    }

    /** [access] is what they have before buying [plan]. */
    fun purchase(activity: Activity, plan: PlusPlan, access: PlusAccess) {
        if (isBusy) return
        phase = PaywallPhase.Purchasing(plan)
        val endsRenewal = plan == PlusPlan.LIFETIME && access.renewsSubscription
        scope.launch {
            val outcome = purchases.purchase(activity, plan)
            phase = if (outcome == PurchaseOutcome.PURCHASED) PaywallPhase.Thanks(plan, endsRenewal) else PaywallPhase.Plans
            notice = when (outcome) {
                PurchaseOutcome.PENDING -> PaywallNotice.PURCHASE_PENDING
                PurchaseOutcome.FAILED -> PaywallNotice.PURCHASE_FAILED
                PurchaseOutcome.PURCHASED, PurchaseOutcome.CANCELLED -> null
            }
        }
    }

    fun restore() {
        if (isBusy) return
        isRestoring = true
        Telemetry.track(AnalyticsEvent.RestoreTapped)
        scope.launch {
            notice = when (purchases.restore()) {
                RestoreOutcome.RESTORED -> PaywallNotice.RESTORED
                RestoreOutcome.NOTHING_TO_RESTORE -> PaywallNotice.NOTHING_TO_RESTORE
                RestoreOutcome.FAILED -> PaywallNotice.RESTORE_FAILED
            }
            isRestoring = false
        }
    }
}
