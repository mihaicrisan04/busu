package com.mihaicrisan.busucluj.feature.plus

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import com.mihaicrisan.busucluj.R
import com.mihaicrisan.busucluj.design.Busu
import com.mihaicrisan.busucluj.design.BusuTheme
import com.mihaicrisan.busucluj.design.DS
import com.mihaicrisan.busucluj.design.PrimaryButton
import com.mihaicrisan.busucluj.design.RollingText
import com.mihaicrisan.busucluj.design.TabularDigits
import com.mihaicrisan.busucluj.plus.PlusOffer
import com.mihaicrisan.busucluj.plus.PlusPlan
import com.mihaicrisan.busucluj.plus.TicketCount
import java.math.BigDecimal

enum class PlanCardStatus { READY, PURCHASING, WAITING }

/** A long price shrinks this far before anything gives, as on iOS. */
private const val PRICE_MIN_SCALE = 0.7f

/** One plan, in the iOS order: what it costs, Continue, then what you get. */
@Composable
fun PlusPlanCard(
    offer: PlusOffer,
    status: PlanCardStatus,
    onContinue: () -> Unit,
    modifier: Modifier = Modifier,
    fold: PlusFold = PlusFold(),
) {
    val colors = PlusPalette.colors
    val isGold = offer.plan == PlusPlan.LIFETIME
    val shape = RoundedCornerShape(DS.Radii.cardFrame)
    val dim by animateFloatAsState(if (status == PlanCardStatus.WAITING) 0.4f else 1f, DS.Motion.snappy(), label = "waiting")
    Box(
        modifier
            .fillMaxWidth()
            .alpha(dim)
            .background(if (isGold) colors.goldCard else Busu.colors.cardInterior, shape)
            .then(if (isGold) Modifier else Modifier.border(1.dp, Busu.colors.cardBorder, shape)),
    ) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = fold.cardVerticalPadding.dp)) {
            Summary(offer, isGold)
            offer.ticketsPerMonth?.let {
                Spacer(Modifier.height(fold.ticketsGap.dp))
                PlusTicketRow(it)
            }
            Spacer(Modifier.height(fold.continueGap.dp))
            ContinueButton(offer.plan, status, isGold, onContinue)
            Spacer(Modifier.height(fold.perksGap.dp))
            Perks(offer, isGold)
        }
        if (isGold) {
            Image(
                painter = painterResource(R.drawable.plus_icon_gold),
                contentDescription = null,
                modifier = Modifier.align(Alignment.TopEnd).padding(18.dp).size(52.dp),
            )
        }
    }
}

@Composable
private fun Summary(offer: PlusOffer, isGold: Boolean) {
    val colors = PlusPalette.colors
    val secondary = MaterialTheme.colorScheme.onSurfaceVariant
    val spoken = when (offer.plan) {
        PlusPlan.YEARLY -> stringResource(R.string.plus_summary_yearly, offer.price, offer.pricePerMonth ?: offer.price)
        PlusPlan.MONTHLY -> stringResource(R.string.plus_summary_monthly, offer.price)
        PlusPlan.LIFETIME -> stringResource(R.string.plus_summary_lifetime, offer.price)
    }
    Column(Modifier.clearAndSetSemantics { contentDescription = spoken }) {
        PlusBadge(stringResource(offer.plan.badgeRes), isGold = isGold)
        Text(
            text = stringResource(offer.plan.titleRes),
            style = plusType(28),
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(top = DS.Space.card),
        )
        Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            RollingText(
                text = offer.price,
                style = plusType(38).copy(fontFeatureSettings = TabularDigits),
                color = MaterialTheme.colorScheme.onSurface,
                // the period is measured first and kept whole; the price shrinks into what's left
                modifier = Modifier.weight(1f, fill = false).alignByBaseline(),
                minScale = PRICE_MIN_SCALE,
            )
            offer.plan.periodRes?.let {
                Text(
                    text = stringResource(it),
                    style = plusType(20),
                    color = secondary,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.alignByBaseline(),
                )
            }
        }
        Row(
            modifier = Modifier.padding(top = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(DS.Space.s),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = when (offer.plan) {
                    PlusPlan.YEARLY -> offer.pricePerMonth?.let { stringResource(R.string.plus_per_month, it) }
                    PlusPlan.MONTHLY -> stringResource(R.string.plus_cancel_anytime)
                    PlusPlan.LIFETIME -> null
                } ?: " ", // Lifetime has no subline: the empty one keeps the three cards level
                style = plusType(16, FontWeight.Bold),
                color = secondary,
                maxLines = 1,
            )
            offer.savingsPercent?.takeIf { it > 0 }?.let { savings ->
                Text(
                    text = "−$savings%",
                    style = plusType(13),
                    color = colors.ctaInk,
                    modifier = Modifier
                        .background(colors.cta, RoundedCornerShape(DS.Radii.pill))
                        .padding(horizontal = DS.Space.s, vertical = 2.dp),
                )
            }
        }
    }
}

@Composable
private fun ContinueButton(plan: PlusPlan, status: PlanCardStatus, isGold: Boolean, onContinue: () -> Unit) {
    val colors = PlusPalette.colors
    val ink = if (isGold) colors.goldCtaInk else colors.ctaInk
    // three cards, three Continue buttons: TalkBack says which plan each one buys
    val label = "${stringResource(R.string.plus_continue)}, ${stringResource(plan.titleRes)}"
    val purchasing = stringResource(R.string.plus_purchasing)
    PrimaryButton(
        onClick = onContinue,
        enabled = status == PlanCardStatus.READY,
        containerColor = if (isGold) colors.goldCta else colors.cta,
        contentColor = ink,
        modifier = Modifier.clearAndSetSemantics {
            contentDescription = label
            role = Role.Button
            if (status == PlanCardStatus.PURCHASING) {
                stateDescription = purchasing
                liveRegion = LiveRegionMode.Polite
            }
            if (status == PlanCardStatus.READY) onClick { onContinue(); true } else disabled()
        },
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = stringResource(R.string.plus_continue),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.alpha(if (status == PlanCardStatus.PURCHASING) 0f else 1f),
            )
            if (status == PlanCardStatus.PURCHASING) {
                CircularProgressIndicator(color = ink, strokeWidth = 2.5.dp, modifier = Modifier.size(22.dp))
            }
        }
    }
}

@Composable
private fun Perks(offer: PlusOffer, isGold: Boolean) {
    val tint = if (isGold) PlusPalette.colors.goldInk else PlusPalette.colors.accent
    Column(verticalArrangement = Arrangement.spacedBy(DS.Space.m)) {
        Perk(PlusIcons.Check, stringResource(R.string.plus_perk_widgets), tint)
        when (offer.plan) {
            PlusPlan.YEARLY -> {
                Perk(PlusIcons.Check, stringResource(R.string.plus_perk_icons), tint)
                offer.monthsOfMonthly?.let { Perk(PlusIcons.Check, stringResource(R.string.plus_perk_months, it), tint) }
            }

            PlusPlan.MONTHLY -> {
                Perk(PlusIcons.Check, stringResource(R.string.plus_perk_icons), tint)
                Perk(PlusIcons.Check, stringResource(R.string.plus_perk_switch), tint)
            }

            PlusPlan.LIFETIME -> {
                Perk(PlusIcons.Star, stringResource(R.string.plus_perk_gold_icons), tint)
                Perk(PlusIcons.Check, stringResource(R.string.plus_perk_what_next), tint)
                Perk(PlusIcons.Coffee, stringResource(R.string.plus_perk_coffee), tint)
            }
        }
    }
}

@Composable
private fun Perk(icon: ImageVector, text: String, tint: Color) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
        Text(text, style = plusType(16, FontWeight.Bold), color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private val PlusPlan.badgeRes: Int
    get() = when (this) {
        PlusPlan.YEARLY -> R.string.plus_badge_yearly
        PlusPlan.MONTHLY -> R.string.plus_badge_monthly
        PlusPlan.LIFETIME -> R.string.plus_badge_lifetime
    }

internal val PlusPlan.titleRes: Int
    get() = when (this) {
        PlusPlan.YEARLY -> R.string.plus_plan_yearly
        PlusPlan.MONTHLY -> R.string.plus_plan_monthly
        PlusPlan.LIFETIME -> R.string.plus_plan_lifetime
    }

private val PlusPlan.periodRes: Int?
    get() = when (this) {
        PlusPlan.YEARLY -> R.string.plus_period_year
        PlusPlan.MONTHLY -> R.string.plus_period_month
        PlusPlan.LIFETIME -> null
    }

@PreviewLightDark
@Composable
private fun PlusPlanCardPreview() {
    BusuTheme {
        Column(Modifier.background(Busu.colors.screen).padding(DS.Space.l), verticalArrangement = Arrangement.spacedBy(DS.Space.l)) {
            PlusPlanCard(
                offer = PlusOffer(PlusPlan.YEARLY, "49.99 lei", "4.17 lei", 58, 5, TicketCount.of(BigDecimal("4.17"))),
                status = PlanCardStatus.PURCHASING,
                onContinue = {},
            )
            PlusPlanCard(PlusOffer(PlusPlan.MONTHLY, "9.99 lei"), PlanCardStatus.WAITING, onContinue = {})
            PlusPlanCard(PlusOffer(PlusPlan.LIFETIME, "249.99 lei"), PlanCardStatus.READY, onContinue = {})
        }
    }
}

/** A small phone with large text: the price shrinks and "/year" stays whole. */
@Preview(widthDp = 292, fontScale = 1.3f)
@Composable
private fun PlusPlanCardNarrowPreview() {
    BusuTheme {
        PlusPlanCard(
            offer = PlusOffer(PlusPlan.YEARLY, "RON 1,249.99", "RON 104.17", 58, 5, TicketCount.of(BigDecimal("4.17"))),
            status = PlanCardStatus.READY,
            onContinue = {},
        )
    }
}
