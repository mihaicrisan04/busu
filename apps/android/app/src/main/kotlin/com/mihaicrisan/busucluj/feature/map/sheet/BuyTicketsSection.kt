package com.mihaicrisan.busucluj.feature.map.sheet

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mihaicrisan.busucluj.R
import com.mihaicrisan.busucluj.design.Busu
import com.mihaicrisan.busucluj.design.BusuTheme
import com.mihaicrisan.busucluj.design.DS
import com.mihaicrisan.busucluj.design.LeadInSubtitle
import com.mihaicrisan.busucluj.design.LineChip
import com.mihaicrisan.busucluj.design.TransitMode
import com.mihaicrisan.busucluj.design.litCard
import com.mihaicrisan.busucluj.telemetry.AnalyticsEvent
import com.mihaicrisan.busucluj.telemetry.Telemetry

private val SmsGreen = Color(0xFF3DC759)
private val Pay24Yellow = Color(0xFFEDD929)

private const val CtpSmsNumber = "7479"
private const val Pay24Package = "com.twentyfourpay"
private const val Pay24StoreUrl = "https://play.google.com/store/apps/details?id=$Pay24Package"

/**
 * Quick ticket purchase for the viewed line — two flat tiles: an SMS ticket
 * (CTP's 7479 with the line number prefilled) and the 24pay app. Each tile is
 * bordered in the brand colour of the app it opens, under a strong litCard rim.
 */
internal fun LazyListScope.buyTicketsSection(
    shortName: String,
    mode: TransitMode,
    color: Color,
    onHeightChange: (Int) -> Unit = {},
) {
    item(key = "buy-tickets") {
        val context = LocalContext.current
        Column(
            modifier = Modifier.onSizeChanged { onHeightChange(it.height) },
            verticalArrangement = Arrangement.spacedBy(DS.Space.s),
        ) {
            LeadInSubtitle {
                Text(stringResource(R.string.sheet_buy_ticket_for))
                LineChip(shortName = shortName, mode = mode, color = color)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(DS.Space.m)) {
                TicketTile(
                    brand = SmsGreen,
                    label = stringResource(R.string.sheet_sms_ticket),
                    onClick = {
                        Telemetry.track(AnalyticsEvent.BuyTicketTapped(AnalyticsEvent.TicketMethod.Sms, shortName))
                        context.openSmsTicket(shortName)
                    },
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(DS.Space.s),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_sheet_message),
                            contentDescription = null,
                            tint = SmsGreen,
                            modifier = Modifier.size(24.dp),
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Text(
                                text = stringResource(R.string.sheet_sms_ticket),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                autoSize = TextAutoSize.StepBased(minFontSize = 11.sp, maxFontSize = 14.sp),
                            )
                            Text(
                                text = stringResource(R.string.sheet_send_to_7479, shortName),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                autoSize = TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = 11.sp),
                            )
                        }
                    }
                }
                TicketTile(
                    brand = Pay24Yellow,
                    label = stringResource(R.string.sheet_24pay),
                    onClick = {
                        Telemetry.track(AnalyticsEvent.BuyTicketTapped(AnalyticsEvent.TicketMethod.Pay24, shortName))
                        context.open24Pay()
                    },
                ) {
                    Image(
                        painter = painterResource(
                            if (Busu.colors.isDark) R.drawable.ticket_24pay_dark else R.drawable.ticket_24pay_light,
                        ),
                        contentDescription = null,
                        modifier = Modifier.height(28.dp),
                    )
                }
            }
        }
    }
}

/**
 * One ticket option on the card surface with a brand-coloured border. Pressing
 * washes the tile in the brand colour and taps out a haptic — no scale, the
 * tiles stay planted.
 */
@Composable
private fun RowScope.TicketTile(
    brand: Color,
    label: String,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val wash by animateColorAsState(
        targetValue = brand.copy(alpha = if (pressed) 0.16f else 0f),
        animationSpec = DS.Motion.snappy(),
        label = "ticket wash",
    )
    val shape = RoundedCornerShape(DS.Radii.card)
    Box(
        modifier = Modifier
            .weight(1f)
            .height(64.dp)
            .clip(shape)
            .background(Busu.colors.cardInterior)
            // an earlier modifier draws over a later one: the rim goes first so
            // it shines on top of the brand border, as on iOS
            .litCard(strong = true)
            .border(1.5.dp, brand.copy(alpha = 0.8f), shape)
            .clickable(interactionSource = interaction, indication = null) {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                onClick()
            }
            .background(wash)
            .semantics { contentDescription = label }
            .padding(horizontal = DS.Space.m),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

private fun Context.openSmsTicket(shortName: String) {
    val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$CtpSmsNumber"))
        .putExtra("sms_body", shortName)
    runCatching { startActivity(intent) }
}

private fun Context.open24Pay() {
    val intent = packageManager.getLaunchIntentForPackage(Pay24Package)
        ?: Intent(Intent.ACTION_VIEW, Uri.parse(Pay24StoreUrl))
    runCatching { startActivity(intent) }
}

@PreviewLightDark
@Composable
private fun BuyTicketsPreview() {
    BusuTheme {
        val color = Busu.colors.forLine(TransitMode.TROLLEYBUS, "31")
        LazyColumn(modifier = Modifier.background(Busu.colors.screen).padding(DS.Space.l)) {
            buyTicketsSection(shortName = "31", mode = TransitMode.TROLLEYBUS, color = color)
        }
    }
}
