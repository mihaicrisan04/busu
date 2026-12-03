package com.mihaicrisan.busucluj.feature.plus

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mihaicrisan.busucluj.R
import com.mihaicrisan.busucluj.design.DS
import com.mihaicrisan.busucluj.design.SettingsIcons
import com.mihaicrisan.busucluj.plus.Plus
import com.mihaicrisan.busucluj.plus.PlusAccess
import com.mihaicrisan.busucluj.plus.PlusOffer
import com.mihaicrisan.busucluj.plus.PlusPlan
import com.mihaicrisan.busucluj.plus.PlusStore

/**
 * Busu+ at the top of Settings: the lockup over [status], one button. Settings
 * puts it in a group card like every other row. During the gift it leads with
 * the gift glyph and opens the gift page, so it doesn't say "Opens Busu+".
 */
@Composable
fun PlusSettingsRow(status: String, onClick: () -> Unit, showsGift: Boolean, modifier: Modifier = Modifier) {
    val accent = PlusPalette.colors.accent
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(
                onClickLabel = if (showsGift) null else stringResource(R.string.plus_opens),
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = DS.Space.l, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(DS.Space.l),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            PlusLockup(accent, size = 22)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                if (showsGift) Icon(PlusIcons.Gift, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
                Text(status, style = plusType(15, FontWeight.SemiBold), color = accent)
            }
        }
        Icon(SettingsIcons.ChevronRight, contentDescription = null, tint = accent, modifier = Modifier.size(24.dp))
    }
}

/** What the Settings row says under "Busu+": the gift, the cheapest month, or the plan and its next date. */
@Composable
fun plusStatus(store: PlusStore): String {
    val access by store.access.collectAsStateWithLifecycle()
    val offers = rememberPlusOffers(store)
    return when (val now = access) {
        is PlusAccess.Gift -> stringResource(R.string.settings_plus_gift_status, dayText(Plus.giftLastDay(now.until)))
        PlusAccess.Free -> PlusOffer.cheapestMonth(offers)?.let { stringResource(R.string.plus_status_from, it) }
            ?: stringResource(R.string.plus_status_features)
        PlusAccess.Lifetime -> stringResource(R.string.plus_plan_lifetime)
        is PlusAccess.Subscribed -> when {
            now.plan == PlusPlan.LIFETIME -> stringResource(R.string.plus_plan_lifetime)
            now.inGrace -> stringResource(R.string.plus_status_billing_issue)
            now.until == null ->
                stringResource(if (now.plan == PlusPlan.YEARLY) R.string.plus_status_yearly else R.string.plus_status_monthly)
            else -> stringResource(
                when {
                    now.plan == PlusPlan.YEARLY && now.renews -> R.string.plus_status_yearly_renews
                    now.plan == PlusPlan.YEARLY -> R.string.plus_status_yearly_ends
                    now.renews -> R.string.plus_status_monthly_renews
                    else -> R.string.plus_status_monthly_ends
                },
                dayText(now.until),
            )
        }
    }
}
