package com.mihaicrisan.busucluj.feature.onboarding

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import com.mihaicrisan.busucluj.R
import com.mihaicrisan.busucluj.design.Busu
import com.mihaicrisan.busucluj.design.BusuTheme
import com.mihaicrisan.busucluj.design.DS
import com.mihaicrisan.busucluj.design.rememberAnimationsEnabled
import com.mihaicrisan.busucluj.design.reveal
import com.mihaicrisan.busucluj.feature.plus.PlusBusArt
import com.mihaicrisan.busucluj.feature.plus.PlusGiftHomeScreen
import com.mihaicrisan.busucluj.feature.plus.PlusGiftIntro
import java.time.Instant
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

// The onboarding's pages, Paper board A `1HK0-0`. Every visual is decorative and
// hidden from TalkBack; each page's entrance plays once, when it first settles.

/** Page 1, the maker's hello: the paywall's bus drives in and stops at the curb. */
@Composable
internal fun HelloPage(active: Boolean, modifier: Modifier = Modifier) {
    val shown = latchOn(active)
    ScrollingPage(modifier) {
        Spacer(Modifier.weight(1f))
        BusAtTheCurb(shown)
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = DS.Space.xl).padding(top = 40.dp),
            verticalArrangement = Arrangement.spacedBy(DS.Space.m),
        ) {
            Text(
                text = stringResource(R.string.onboarding_hello_title),
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.reveal(shown, delayMillis = 650).semantics { heading() },
            )
            Text(
                text = stringResource(R.string.onboarding_hello_body),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.reveal(shown, delayMillis = 750),
            )
        }
    }
}

/**
 * The maker bus, 460 × 178 and 12 in from the left so it runs off the right
 * edge, its wheels on a full-width curb. It drives in from the right once;
 * with animations removed it fades in where it stops.
 */
@Composable
private fun BusAtTheCurb(shown: Boolean) {
    val animations = rememberAnimationsEnabled()
    // the share of the page's width still to drive
    val drive = remember { Animatable(if (animations) 1f else 0f) }
    LaunchedEffect(shown) {
        if (shown && animations) drive.animateTo(0f, tween(600, easing = FastOutSlowInEasing))
    }
    val alpha by animateFloatAsState(if (shown || animations) 1f else 0f, DS.Motion.fade(), label = "bus")
    Column(Modifier.fillMaxWidth().clearAndSetSemantics {}) {
        BoxWithConstraints(Modifier.fillMaxWidth().height(BusHeight).clipToBounds()) {
            val travel = maxWidth
            Image(
                painter = painterResource(PlusBusArt.SIDE.drawable),
                contentDescription = null,
                modifier = Modifier
                    .wrapContentWidth(Alignment.Start, unbounded = true)
                    .size(width = BusWidth, height = BusHeight)
                    .offset { IntOffset((DS.Space.m + travel * drive.value).roundToPx(), 0) }
                    .graphicsLayer { this.alpha = alpha },
            )
        }
        Box(Modifier.fillMaxWidth().height(3.dp).background(MaterialTheme.colorScheme.outline))
    }
}

/** Page 2: a station's next buses, the station sheet in miniature. */
@Composable
internal fun StopPage(active: Boolean, modifier: Modifier = Modifier) {
    val shown = latchOn(active)
    OnboardingPage(
        shown = shown,
        title = stringResource(R.string.onboarding_stop_title),
        body = stringResource(R.string.onboarding_stop_body),
        modifier = modifier,
        visual = { OnboardingStationCard(shown) },
    )
}

/** Page 3: a line's timetable wheels and the favourite star. */
@Composable
internal fun TimetablesPage(active: Boolean, modifier: Modifier = Modifier) {
    val shown = latchOn(active)
    OnboardingPage(
        shown = shown,
        title = stringResource(R.string.onboarding_timetables_title),
        body = stringResource(R.string.onboarding_timetables_body),
        modifier = modifier,
        visual = { OnboardingTimetableCard(shown) },
    )
}

/**
 * Page 4, the location primer; the CTA under it fires the system dialog. Once
 * the permission is denied the page turns into "Location is off" in place.
 */
@Composable
internal fun LocationPage(active: Boolean, isOff: Boolean, modifier: Modifier = Modifier) {
    val shown = latchOn(active)
    Crossfade(targetState = isOff, modifier = modifier, animationSpec = DS.Motion.fade(), label = "location") { off ->
        if (off) {
            OnboardingPage(
                shown = shown,
                title = stringResource(R.string.location_denied_title),
                body = stringResource(R.string.onboarding_location_off_body),
                visual = { LocationBeacon(BeaconGlyph.LOCATION_OFF, shown) },
            )
        } else {
            OnboardingPage(
                shown = shown,
                title = stringResource(R.string.onboarding_location_title),
                body = stringResource(R.string.onboarding_location_subtitle),
                visual = { LocationBeacon(BeaconGlyph.LOCATION, shown) },
            ) {
                // fine print at the foot of the page: there to be fair, not to talk anyone out of it
                Text(
                    text = stringResource(R.string.onboarding_location_optional),
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = DS.Space.xl).reveal(shown, delayMillis = 500),
                )
            }
        }
    }
}

/** Page 5: anonymous usage data, on by default. Nothing is stored or sent until onboarding finishes. */
@Composable
internal fun UsagePage(
    active: Boolean,
    shareUsageData: Boolean,
    onShareUsageDataChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val shown = latchOn(active)
    OnboardingPage(
        shown = shown,
        title = stringResource(R.string.onboarding_usage_title),
        body = stringResource(R.string.onboarding_usage_body),
        modifier = modifier,
        visual = { LocationBeacon(BeaconGlyph.USAGE, shown) },
    ) {
        Column(
            modifier = Modifier.reveal(shown, delayMillis = 500),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(DS.Space.m),
        ) {
            UsageDataCard(checked = shareUsageData, onCheckedChange = onShareUsageDataChange)
            Text(
                text = stringResource(R.string.onboarding_usage_footnote),
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/** Page 6, while the launch gift runs: Busu+ is already on, and the widgets it unlocks on a home screen. */
@Composable
internal fun GiftPage(active: Boolean, lastDay: Instant, modifier: Modifier = Modifier) {
    val shown = latchOn(active)
    // the text follows once the widgets are up
    var introShown by remember { mutableStateOf(false) }
    LaunchedEffect(shown) {
        if (!shown) return@LaunchedEffect
        delay(GiftIntroDelayMillis)
        introShown = true
    }
    VisualPage(
        modifier = modifier,
        visual = {
            BoxWithConstraints {
                PlusGiftHomeScreen(width = min(GiftHomeScreenWidth, maxWidth), shown = shown)
            }
        },
    ) {
        PlusGiftIntro(
            lastDay = lastDay,
            message = stringResource(R.string.onboarding_gift_body),
            shown = introShown,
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

/** Pages 2 to 5: the visual over the centred title and body, then [below] (a line, a card). */
@Composable
private fun OnboardingPage(
    shown: Boolean,
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    visual: @Composable () -> Unit,
    below: @Composable ColumnScope.() -> Unit = {},
) {
    VisualPage(modifier, visual) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(DS.Space.l),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center,
                modifier = Modifier.reveal(shown, delayMillis = 300).semantics { heading() },
            )
            Text(
                text = body,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.reveal(shown, delayMillis = 400),
            )
            below()
        }
    }
}

/**
 * Pages 2 to 6: [text] at the bottom and [visual] centred in the room left
 * above it, shrunk down to [MinVisualScale] when that room is short. The page
 * scrolls only when even the smallest visual doesn't fit.
 */
@Composable
private fun VisualPage(modifier: Modifier = Modifier, visual: @Composable () -> Unit, text: @Composable () -> Unit) {
    BoxWithConstraints(modifier.fillMaxSize()) {
        val pageHeight = constraints.maxHeight
        Layout(
            // boxed, so a slot that emits several nodes still measures as one
            contents = listOf<@Composable () -> Unit>({ Box { visual() } }, { Box { text() } }),
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = DS.Space.xl),
        ) { (visualSlot, textSlot), constraints ->
            val width = constraints.maxWidth
            val fitWidth = Constraints(maxWidth = width)
            val textPart = textSlot.single().measure(fitWidth)
            val visualPart = visualSlot.single().measure(fitWidth)
            val gap = VisualGap.roundToPx()
            val room = pageHeight - textPart.height - gap
            val scale = if (visualPart.height > 0) (room.toFloat() / visualPart.height).coerceIn(MinVisualScale, 1f) else 1f
            val visualHeight = (visualPart.height * scale).roundToInt()
            val height = maxOf(pageHeight, visualHeight + gap + textPart.height)
            val textTop = height - textPart.height
            layout(width, height) {
                visualPart.placeWithLayer(x = (width - visualPart.width) / 2, y = (textTop - gap - visualHeight) / 2) {
                    scaleX = scale
                    scaleY = scale
                    transformOrigin = TransformOrigin(0.5f, 0f)
                }
                textPart.place(x = (width - textPart.width) / 2, y = textTop)
            }
        }
    }
}

/**
 * The hello page's frame: at least the page's height, so a weighted spacer can
 * push its content down, and scrolling only when the content outgrows it
 * (small phones at large text sizes).
 */
@Composable
private fun ScrollingPage(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    BoxWithConstraints(modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .heightIn(min = maxHeight),
            horizontalAlignment = Alignment.CenterHorizontally,
            content = content,
        )
    }
}

/** Latches true the first time the page becomes the settled one. */
@Composable
private fun latchOn(active: Boolean): Boolean {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(active) { if (active) shown = true }
    return shown
}

/** What the beacon holds, at its size on the 200 dp beacon; "location off" greys the beacon out. */
private enum class BeaconGlyph(val size: Float, val isOff: Boolean = false) {
    LOCATION(size = 0.2f),
    LOCATION_OFF(size = 0.22f, isOff = true),
    USAGE(size = 0.2f),
    ;

    val icon: ImageVector
        get() = when (this) {
            LOCATION -> OnboardingIcons.Locate
            LOCATION_OFF -> OnboardingIcons.LocateOff
            USAGE -> OnboardingIcons.Chart
        }
}

/**
 * The user-location dot, oversized and ringed by two static halos: the "you are
 * here" read without any looping motion. It reveals once.
 */
@Composable
private fun LocationBeacon(glyph: BeaconGlyph, shown: Boolean) {
    val tone = if (glyph.isOff) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary
    val ink = if (glyph.isOff) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.onPrimary
    val side = BeaconSize
    Box(
        modifier = Modifier.size(side).clearAndSetSemantics {}.reveal(shown, delayMillis = 100),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(side * 0.95f).background(tone.copy(alpha = 0.08f), CircleShape))
        Box(Modifier.size(side * 0.7f).background(tone.copy(alpha = 0.12f), CircleShape))
        Box(Modifier.size(side * 0.48f).background(tone, CircleShape), contentAlignment = Alignment.Center) {
            Icon(glyph.icon, contentDescription = null, tint = ink, modifier = Modifier.size(side * glyph.size))
        }
    }
}

private val BusWidth = 460.dp
private val BusHeight = 178.dp
private val BeaconSize = 200.dp
private val VisualGap = DS.Space.l
private const val MinVisualScale = 0.5f
private val GiftHomeScreenWidth = 332.dp
private const val GiftIntroDelayMillis = 300L

@PreviewLightDark
@Composable
private fun HelloPagePreview() {
    BusuTheme {
        Box(Modifier.background(Busu.colors.screen)) { HelloPage(active = true) }
    }
}

@PreviewLightDark
@Composable
private fun StopPagePreview() {
    BusuTheme {
        Box(Modifier.background(Busu.colors.screen)) { StopPage(active = true) }
    }
}

@PreviewLightDark
@Composable
private fun TimetablesPagePreview() {
    BusuTheme {
        Box(Modifier.background(Busu.colors.screen)) { TimetablesPage(active = true) }
    }
}

@PreviewLightDark
@Composable
private fun LocationOffPagePreview() {
    BusuTheme {
        Box(Modifier.background(Busu.colors.screen)) { LocationPage(active = true, isOff = true) }
    }
}

@PreviewLightDark
@Composable
private fun UsagePagePreview() {
    BusuTheme {
        Box(Modifier.background(Busu.colors.screen)) {
            UsagePage(active = true, shareUsageData = true, onShareUsageDataChange = {})
        }
    }
}
