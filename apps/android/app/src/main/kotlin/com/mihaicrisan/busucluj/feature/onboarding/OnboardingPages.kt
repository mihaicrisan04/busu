package com.mihaicrisan.busucluj.feature.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import com.mihaicrisan.busucluj.R
import com.mihaicrisan.busucluj.design.Busu
import com.mihaicrisan.busucluj.design.BusuIcon
import com.mihaicrisan.busucluj.design.BusuTheme
import com.mihaicrisan.busucluj.design.DS
import com.mihaicrisan.busucluj.design.LineNumber
import com.mihaicrisan.busucluj.design.Nunito
import com.mihaicrisan.busucluj.design.TransitMode
import com.mihaicrisan.busucluj.design.iconRes
import com.mihaicrisan.busucluj.design.litCard

/** Page 1 — the identity: app mark, name, one-line promise. */
@Composable
internal fun WelcomePage(active: Boolean, modifier: Modifier = Modifier) {
    val shown = latchOn(active)
    ScrollingPage(modifier) {
        Spacer(Modifier.weight(1f))
        BusuIcon(size = 118.dp, modifier = Modifier.reveal(shown, delayMillis = 100).clearAndSetSemantics {})
        Spacer(Modifier.height(DS.Space.l))
        Text(
            text = stringResource(R.string.onboarding_welcome_title),
            style = MaterialTheme.typography.displayMedium,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
            modifier = Modifier.reveal(shown, delayMillis = 250),
        )
        Spacer(Modifier.height(DS.Space.s))
        Text(
            text = stringResource(R.string.onboarding_welcome_subtitle),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.reveal(shown, delayMillis = 350),
        )
        Spacer(Modifier.weight(2f))
    }
}

/** Page 2 — the live map: floating vehicle pins in the three mode purples. */
@Composable
internal fun LivePage(active: Boolean, modifier: Modifier = Modifier) {
    val shown = latchOn(active)
    OnboardingPage(
        shown = shown,
        title = stringResource(R.string.onboarding_live_title),
        subtitle = stringResource(R.string.onboarding_live_subtitle),
        modifier = modifier,
    ) {
        Box(Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) {
            VehicleChip(
                number = "101",
                mode = TransitMode.TRAM,
                selected = true,
                modifier = Modifier.offset(x = (-70).dp, y = (-36).dp).reveal(shown, delayMillis = 100, bleed = CardShadowBleed),
            )
            VehicleChip(
                number = "25",
                mode = TransitMode.TROLLEYBUS,
                modifier = Modifier.offset(x = 72.dp, y = (-62).dp).reveal(shown, delayMillis = 200, bleed = CardShadowBleed),
            )
            VehicleChip(
                number = "35",
                mode = TransitMode.BUS,
                modifier = Modifier.offset(x = 16.dp, y = 52.dp).reveal(shown, delayMillis = 300, bleed = CardShadowBleed),
            )
        }
    }
}

/** Page 3 — schedules + favourites: a mini departure card, rows staggering in. */
@Composable
internal fun SchedulesPage(active: Boolean, modifier: Modifier = Modifier) {
    val shown = latchOn(active)
    OnboardingPage(
        shown = shown,
        title = stringResource(R.string.onboarding_schedules_title),
        subtitle = stringResource(R.string.onboarding_schedules_subtitle),
        modifier = modifier,
    ) {
        DeparturesCard(shown)
    }
}

/**
 * Page 4 — the location primer: the honest scope, before the system prompt. Also
 * asks for usage data, since every path out of onboarding passes through here;
 * the card sits under the page so it always clears the dots.
 */
@Composable
internal fun LocationPage(
    active: Boolean,
    shareUsageData: Boolean,
    onShareUsageDataChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val shown = latchOn(active)
    Column(modifier.fillMaxSize()) {
        OnboardingPage(
            shown = shown,
            title = stringResource(R.string.onboarding_location_title),
            subtitle = stringResource(R.string.onboarding_location_subtitle),
            modifier = Modifier.weight(1f),
        ) { pageHeight ->
            LocationBeacon(Modifier.height(min(200.dp, pageHeight * 0.4f)).reveal(shown, delayMillis = 100))
        }
        UsageDataCard(
            checked = shareUsageData,
            onCheckedChange = onShareUsageDataChange,
            modifier = Modifier
                .padding(horizontal = DS.Space.xl)
                .padding(bottom = DS.Space.l)
                .reveal(shown, delayMillis = 500),
        )
    }
}

@Composable
private fun UsageDataCard(checked: Boolean, onCheckedChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(DS.Radii.card))
            .background(Busu.colors.cardInterior)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange)
            .padding(DS.Space.card),
        horizontalArrangement = Arrangement.spacedBy(DS.Space.m),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = stringResource(R.string.settings_usage_data),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = stringResource(R.string.settings_usage_data_subtitle),
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}

/**
 * Shared page anatomy: centered visual, heavy title, secondary subtitle — title
 * and subtitle reveal on the same stagger everywhere. [visual] gets the page
 * height so it can shrink on small phones.
 */
@Composable
private fun OnboardingPage(
    shown: Boolean,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    visual: @Composable ColumnScope.(pageHeight: Dp) -> Unit = {},
) {
    ScrollingPage(modifier) { pageHeight ->
        Spacer(Modifier.weight(1f))
        Box(Modifier.clearAndSetSemantics {}) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) { visual(pageHeight) }
        }
        Spacer(Modifier.height(DS.Space.l))
        Text(
            text = title,
            style = MaterialTheme.typography.displaySmall,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
            modifier = Modifier.reveal(shown, delayMillis = 300),
        )
        Spacer(Modifier.height(DS.Space.s))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.reveal(shown, delayMillis = 400),
        )
        Spacer(Modifier.weight(2f))
    }
}

/**
 * A page that scrolls only when its content outgrows it (small phones at large
 * text sizes); otherwise the weighted spacers centre it like a static page.
 */
@Composable
private fun ScrollingPage(modifier: Modifier = Modifier, content: @Composable ColumnScope.(pageHeight: Dp) -> Unit) {
    BoxWithConstraints(modifier.fillMaxSize()) {
        val pageHeight = maxHeight
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .heightIn(min = pageHeight)
                .padding(horizontal = DS.Space.xl),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            content(pageHeight)
        }
    }
}

/** Latches true the first time the page becomes the settled one. */
@Composable
private fun latchOn(active: Boolean): Boolean {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(active) { if (active) shown = true }
    return shown
}

/**
 * A scaled-up copy of the map's detailed vehicle pin: neutral surface, mode glyph
 * and heavy number in the route purple; [selected] flips to the route-colour fill
 * with white content, exactly like a tapped pin.
 */
@Composable
private fun VehicleChip(
    number: String,
    mode: TransitMode,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
) {
    val color = Busu.colors.forLine(mode, number)
    val shape = RoundedCornerShape(15.dp)
    val content = if (selected) Color.White else color
    Row(
        modifier = modifier
            .cardShadow(shape)
            .background(if (selected) color else Busu.colors.cardInterior, shape)
            .litCard(15.dp)
            .height(56.dp)
            .padding(horizontal = 15.dp),
        horizontalArrangement = Arrangement.spacedBy(DS.Space.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(mode.iconRes), contentDescription = null, tint = content, modifier = Modifier.size(22.dp))
        Text(number, color = content, fontFamily = Nunito, fontWeight = FontWeight.ExtraBold, fontSize = 25.sp)
    }
}

private val CardShadowRadius = 5.dp
private val CardShadowOffset = DpOffset(0.dp, 2.dp)

/** How far [cardShadow] reaches past its card, so a reveal leaves it room. */
private val CardShadowBleed = CardShadowRadius * 2 + CardShadowOffset.y

/** The iOS `litCard` drop shadow: soft and neutral, pushed harder in dark where the screen swallows it. */
@Composable
private fun Modifier.cardShadow(shape: Shape): Modifier = dropShadow(
    shape = shape,
    shadow = Shadow(
        radius = CardShadowRadius,
        color = Color.Black,
        offset = CardShadowOffset,
        alpha = if (Busu.colors.isDark) 0.45f else 0.08f,
    ),
)

@Composable
private fun DeparturesCard(shown: Boolean) {
    val shape = RoundedCornerShape(DS.Radii.card)
    Column(
        modifier = Modifier
            .widthIn(max = 330.dp)
            .reveal(shown, delayMillis = 100, bleed = CardShadowBleed)
            .cardShadow(shape)
            .background(Busu.colors.cardInterior, shape)
            .litCard(),
    ) {
        DepartureRow("101", TransitMode.TRAM, "Piața Gării", "3", starred = true, modifier = Modifier.reveal(shown, 150))
        RowDivider()
        DepartureRow("25", TransitMode.TROLLEYBUS, "Grigorescu", "7", modifier = Modifier.reveal(shown, 250))
        RowDivider()
        DepartureRow("35", TransitMode.BUS, "Zorilor", "12", modifier = Modifier.reveal(shown, 350))
    }
}

@Composable
private fun RowDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(start = 68.dp),
        color = Busu.colors.cardBorder,
    )
}

@Composable
private fun DepartureRow(
    shortName: String,
    mode: TransitMode,
    destination: String,
    minutes: String,
    modifier: Modifier = Modifier,
    starred: Boolean = false,
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = DS.Space.card, vertical = DS.Space.m),
        horizontalArrangement = Arrangement.spacedBy(DS.Space.card),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LineNumber(
            shortName = shortName,
            color = Busu.colors.forLine(mode, shortName),
            size = 28.sp,
            modifier = Modifier.width(54.dp),
        )
        Row(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(DS.Space.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = destination,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
            if (starred) {
                Icon(
                    painter = painterResource(R.drawable.ic_sheet_star_filled),
                    contentDescription = null,
                    tint = Busu.colors.favorite,
                    modifier = Modifier.size(13.dp),
                )
            }
        }
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                text = minutes,
                fontFamily = Nunito,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 22.sp,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = stringResource(R.string.onboarding_minutes_short),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 3.dp),
            )
        }
    }
}

/**
 * The user-location dot, oversized and ringed by two static halos — the "you are
 * here" read without any looping motion. Draws at whatever height it's given.
 */
@Composable
private fun LocationBeacon(modifier: Modifier = Modifier) {
    val accent = MaterialTheme.colorScheme.primary
    BoxWithConstraints(modifier = modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val side = min(maxWidth, maxHeight)
        Box(Modifier.size(side * 0.95f).background(accent.copy(alpha = 0.08f), CircleShape))
        Box(Modifier.size(side * 0.7f).background(accent.copy(alpha = 0.12f), CircleShape))
        Box(
            modifier = Modifier.size(side * 0.48f).background(accent, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = OnboardingIcons.Locate,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(side * 0.22f),
            )
        }
    }
}

@PreviewLightDark
@Composable
private fun WelcomePagePreview() {
    BusuTheme {
        Box(Modifier.background(Busu.colors.screen)) { WelcomePage(active = true) }
    }
}

@PreviewLightDark
@Composable
private fun LivePagePreview() {
    BusuTheme {
        Box(Modifier.background(Busu.colors.screen)) { LivePage(active = true) }
    }
}

@PreviewLightDark
@Composable
private fun SchedulesPagePreview() {
    BusuTheme {
        Box(Modifier.background(Busu.colors.screen)) { SchedulesPage(active = true) }
    }
}

@PreviewLightDark
@Composable
private fun LocationPagePreview() {
    BusuTheme {
        Box(Modifier.background(Busu.colors.screen)) {
            LocationPage(active = true, shareUsageData = true, onShareUsageDataChange = {})
        }
    }
}
