package com.mihaicrisan.busucluj.feature.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mihaicrisan.busucluj.R
import com.mihaicrisan.busucluj.design.Busu
import com.mihaicrisan.busucluj.design.BusuTheme
import com.mihaicrisan.busucluj.design.DS
import com.mihaicrisan.busucluj.design.LineNumber
import com.mihaicrisan.busucluj.design.Nunito
import com.mihaicrisan.busucluj.design.TransitMode
import com.mihaicrisan.busucluj.design.TransitPalette
import com.mihaicrisan.busucluj.design.iconRes

/** Page 1 — the identity: app mark, name, one-line promise. */
@Composable
internal fun WelcomePage(active: Boolean, modifier: Modifier = Modifier) {
    val shown = latchOn(active)
    Column(
        modifier = modifier.fillMaxSize().padding(horizontal = DS.Space.xl),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.weight(1f))
        AppMark(Modifier.reveal(shown, delayMillis = 100).clearAndSetSemantics {})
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
                modifier = Modifier.offset(x = (-70).dp, y = (-36).dp).reveal(shown, delayMillis = 100),
            )
            VehicleChip(
                number = "25",
                mode = TransitMode.TROLLEYBUS,
                modifier = Modifier.offset(x = 72.dp, y = (-62).dp).reveal(shown, delayMillis = 200),
            )
            VehicleChip(
                number = "35",
                mode = TransitMode.BUS,
                modifier = Modifier.offset(x = 16.dp, y = 52.dp).reveal(shown, delayMillis = 300),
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

/** Page 4 — the location primer: the honest scope, before the system prompt. */
@Composable
internal fun LocationPage(active: Boolean, modifier: Modifier = Modifier) {
    val shown = latchOn(active)
    OnboardingPage(
        shown = shown,
        title = stringResource(R.string.onboarding_location_title),
        subtitle = stringResource(R.string.onboarding_location_subtitle),
        modifier = modifier,
    ) {
        LocationBeacon(Modifier.height(200.dp).reveal(shown, delayMillis = 100))
    }
}

/**
 * Shared page anatomy: centered visual, heavy title, secondary subtitle — title
 * and subtitle reveal on the same stagger everywhere.
 */
@Composable
private fun OnboardingPage(
    shown: Boolean,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    visual: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier.fillMaxSize().padding(horizontal = DS.Space.xl),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.weight(1f))
        Box(Modifier.clearAndSetSemantics {}) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, content = visual)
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

/** Latches true the first time the page becomes the settled one. */
@Composable
private fun latchOn(active: Boolean): Boolean {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(active) { if (active) shown = true }
    return shown
}

/**
 * Our own mark — a friendly front-facing bus drawn in code on the identity
 * gradient, fixed like an app icon so it reads the same in both themes.
 */
@Composable
private fun AppMark(modifier: Modifier = Modifier) {
    val deep = TransitPalette.TramLight
    val mid = TransitPalette.TrolleybusLight
    Box(
        modifier = modifier
            .size(118.dp)
            .background(
                Brush.linearGradient(listOf(mid, deep)),
                RoundedCornerShape(DS.Radii.cardFrame),
            ),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy((-7).dp),
        ) {
            Column(
                modifier = Modifier
                    .width(76.dp)
                    .background(Color.White, RoundedCornerShape(20.dp))
                    .padding(vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(Modifier.size(width = 30.dp, height = 6.dp).background(deep.copy(alpha = 0.35f), CircleShape))
                Box(
                    Modifier
                        .size(width = 58.dp, height = 26.dp)
                        .background(deep.copy(alpha = 0.22f), RoundedCornerShape(8.dp)),
                )
                Row(Modifier.width(58.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Headlight()
                    Headlight()
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(32.dp)) {
                Wheel()
                Wheel()
            }
        }
    }
}

@Composable
private fun Headlight() {
    Box(Modifier.size(10.dp).background(Color(0xFFFFD666), CircleShape))
}

@Composable
private fun Wheel() {
    Box(
        modifier = Modifier.size(16.dp).background(Color(0xFF292929), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(6.dp).background(Color.White.copy(alpha = 0.85f), CircleShape))
    }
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
    val color = Busu.colors.forMode(mode)
    val shape = RoundedCornerShape(15.dp)
    val content = if (selected) Color.White else color
    Row(
        modifier = modifier
            .shadow(4.dp, shape)
            .background(if (selected) color else Busu.colors.cardInterior, shape)
            .height(56.dp)
            .padding(horizontal = 15.dp),
        horizontalArrangement = Arrangement.spacedBy(DS.Space.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(mode.iconRes), contentDescription = null, tint = content, modifier = Modifier.size(22.dp))
        Text(number, color = content, fontFamily = Nunito, fontWeight = FontWeight.ExtraBold, fontSize = 25.sp)
    }
}

@Composable
private fun DeparturesCard(shown: Boolean) {
    val shape = RoundedCornerShape(DS.Radii.card)
    Column(
        modifier = Modifier
            .widthIn(max = 330.dp)
            .reveal(shown, delayMillis = 100)
            .shadow(6.dp, shape)
            .background(Busu.colors.cardInterior, shape),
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
            color = Busu.colors.forMode(mode),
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
 * here" read without any looping motion.
 */
@Composable
private fun LocationBeacon(modifier: Modifier = Modifier) {
    val accent = MaterialTheme.colorScheme.primary
    Box(modifier = modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Box(Modifier.size(190.dp).background(accent.copy(alpha = 0.08f), CircleShape))
        Box(Modifier.size(140.dp).background(accent.copy(alpha = 0.12f), CircleShape))
        Box(
            modifier = Modifier.size(96.dp).background(accent, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = OnboardingIcons.Locate,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(44.dp),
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
        Box(Modifier.background(Busu.colors.screen)) { LocationPage(active = true) }
    }
}
