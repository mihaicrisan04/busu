package com.mihaicrisan.busucluj.feature.plus

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import com.mihaicrisan.busucluj.R
import com.mihaicrisan.busucluj.design.Busu
import com.mihaicrisan.busucluj.design.BusuTheme
import com.mihaicrisan.busucluj.design.DS
import com.mihaicrisan.busucluj.design.PrimaryButton
import com.mihaicrisan.busucluj.plus.PlusPlan

/**
 * After a purchase: thanks and what's now theirs. A subscription opens on the
 * bus's windows, its passengers facing you; Lifetime on the coffee and the gold icon.
 * [endsRenewal]: Lifetime replaced a renewing subscription, which won't renew.
 */
@Composable
fun PlusThanksScreen(
    plan: PlusPlan,
    onDone: () -> Unit,
    onUseGoldIcon: () -> Unit,
    modifier: Modifier = Modifier,
    endsRenewal: Boolean = false,
) {
    val colors = PlusPalette.colors
    val isLifetime = plan == PlusPlan.LIFETIME
    Column(modifier.fillMaxSize().background(Busu.colors.screen).systemBarsPadding().padding(bottom = DS.Space.l)) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(top = if (isLifetime) 72.dp else 48.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (isLifetime) LifetimeArt() else SubscriptionArt()
            Text(
                text = stringResource(R.string.plus_thanks_title),
                style = plusType(36),
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(top = 40.dp, bottom = DS.Space.m).semantics { heading() },
            )
            Column(
                modifier = Modifier.widthIn(max = 340.dp).padding(horizontal = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(DS.Space.xs),
            ) {
                plan.thanksLines.forEach {
                    Text(
                        text = stringResource(it),
                        style = plusType(18, FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
            if (endsRenewal) {
                Text(
                    text = stringResource(R.string.plus_thanks_renewal_ended),
                    style = plusType(15, FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .padding(top = DS.Space.xl)
                        .widthIn(max = 340.dp)
                        .padding(horizontal = 28.dp)
                        .background(colors.chip, RoundedCornerShape(DS.Radii.card))
                        .padding(horizontal = DS.Space.card, vertical = DS.Space.m),
                )
            }
        }
        Column(
            modifier = Modifier.padding(horizontal = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(DS.Space.s),
        ) {
            if (isLifetime) {
                PrimaryButton(onClick = onUseGoldIcon, containerColor = colors.goldCta, contentColor = colors.goldCtaInk) {
                    ActionLabel(R.string.plus_use_gold_icon)
                }
                TextButton(onClick = onDone, colors = ButtonDefaults.textButtonColors(contentColor = colors.accent)) {
                    ActionLabel(R.string.plus_done)
                }
            } else {
                PrimaryButton(onClick = onDone, containerColor = colors.cta, contentColor = colors.ctaInk) {
                    ActionLabel(R.string.plus_done)
                }
            }
        }
    }
}

@Composable
private fun ActionLabel(text: Int) {
    Text(stringResource(text), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
}

@Composable
private fun SubscriptionArt() {
    Image(
        painter = painterResource(PlusBusArt.WINDOWS.drawable),
        contentDescription = null,
        contentScale = ContentScale.FillWidth,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun LifetimeArt() {
    Box {
        Image(painterResource(R.drawable.plus_coffee), contentDescription = null, modifier = Modifier.size(230.dp))
        Image(
            painter = painterResource(R.drawable.plus_icon_gold),
            contentDescription = null,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .offset(x = 22.dp, y = 6.dp)
                .rotate(8f)
                .shadow(7.dp, RoundedCornerShape(DS.Radii.cardFrame))
                .size(92.dp),
        )
    }
}

private val PlusPlan.thanksLines: List<Int>
    get() = when (this) {
        PlusPlan.LIFETIME -> listOf(R.string.plus_thanks_lifetime, R.string.plus_thanks_coffee)
        PlusPlan.YEARLY -> listOf(R.string.plus_thanks_yearly, R.string.plus_thanks_yours)
        PlusPlan.MONTHLY -> listOf(R.string.plus_thanks_monthly, R.string.plus_thanks_yours)
    }

@PreviewLightDark
@Composable
private fun PlusThanksScreenPreview() {
    BusuTheme { PlusThanksScreen(PlusPlan.LIFETIME, onDone = {}, onUseGoldIcon = {}, endsRenewal = true) }
}
