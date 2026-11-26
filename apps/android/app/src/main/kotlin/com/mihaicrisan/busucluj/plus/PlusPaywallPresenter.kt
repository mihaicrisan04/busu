package com.mihaicrisan.busucluj.plus

import com.mihaicrisan.busucluj.telemetry.AnalyticsEvent
import com.mihaicrisan.busucluj.telemetry.Telemetry
import java.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.launch

/**
 * Puts the Busu+ paywall up full screen over whatever is showing, so Settings,
 * `busu://plus` and later the launch cadence open it the same way. It owns the
 * showing's [PlusPaywallModel], which outlives the screen that draws it.
 */
class PlusPaywallPresenter(
    private val purchases: PlusPurchases,
    private val scope: CoroutineScope,
    /** Busu+ can be bought: a RevenueCat key is set, or it's a debug build with pretend purchases. */
    val isAvailable: Boolean,
) {
    private val _model = MutableStateFlow<PlusPaywallModel?>(null)
    val model: StateFlow<PlusPaywallModel?> = _model.asStateFlow()

    /**
     * [plan] is the card it opens on: Lifetime for the gold icon; [slide] the hero
     * slide, the lock screen one for a way into the live notification. The rest is for
     * Settings → Developer, which opens the paywall in any state. Null when
     * Busu+ can't be bought or a paywall is already up.
     */
    fun present(
        trigger: PaywallTrigger,
        plan: PlusPlan = PlusPlan.YEARLY,
        slide: PlusSlide = PlusSlide.WIDGETS,
        phase: PaywallPhase = PaywallPhase.Plans,
        purchases: PlusPurchases = this.purchases,
        giftEnd: (PlusAccess) -> Instant? = { (it as? PlusAccess.Gift)?.until },
    ): PlusPaywallModel? {
        if (!isAvailable) return null
        val model = PlusPaywallModel(purchases, scope, trigger, plan, slide, phase, giftEnd)
        if (!_model.compareAndSet(null, model)) return null
        Telemetry.track(AnalyticsEvent.PaywallShown(trigger))
        scope.launch { this@PlusPaywallPresenter.purchases.loadMissingProducts() }
        return model
    }

    /** The paywall a [PlusLink] asks for. */
    fun open(link: PlusLink): PlusPaywallModel? = present(link.trigger, slide = link.slide)

    fun dismiss() {
        val closed = _model.getAndUpdate { null } ?: return
        Telemetry.track(AnalyticsEvent.PaywallDismissed(closed.secondsShown))
    }
}
