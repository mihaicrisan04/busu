package com.mihaicrisan.busucluj.feature.plus

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mihaicrisan.busucluj.R
import com.mihaicrisan.busucluj.design.Busu
import com.mihaicrisan.busucluj.design.DS
import com.mihaicrisan.busucluj.design.SettingsIcons
import com.mihaicrisan.busucluj.design.openUrl
import com.mihaicrisan.busucluj.plus.PaywallNotice
import com.mihaicrisan.busucluj.plus.PaywallPhase
import com.mihaicrisan.busucluj.plus.Plus
import com.mihaicrisan.busucluj.plus.PlusAccess
import com.mihaicrisan.busucluj.plus.PlusOffer
import com.mihaicrisan.busucluj.plus.PlusPaywallModel
import com.mihaicrisan.busucluj.plus.PlusPaywallPresenter
import com.mihaicrisan.busucluj.plus.PlusPlan
import com.mihaicrisan.busucluj.plus.PlusStore
import com.mihaicrisan.busucluj.telemetry.AnalyticsEvent
import com.mihaicrisan.busucluj.telemetry.Telemetry
import java.time.Instant
import kotlin.math.abs
import kotlin.math.min
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

/** How far the plan cards rise into the hero. */
private val CardsOverlap = 104.dp

/** The hero stays flat this far under its dots, then melts into the page over [HeroFadeHeight], mostly behind the cards. */
private val HeroFadeLead = DS.Space.s
private val HeroFadeHeight = 240.dp
private const val HERO_FADE_STEPS = 8

/** The next card peeks this much past the screen's edge. */
private val CardPeek = 36.dp
private val CardsMargin = 20.dp
private val MinCardWidth = 280.dp

/** The floating lockup and close button, below the status bar. */
private val BarHeight = 52.dp
private val BarControlSize = 40.dp

/** Keeps the status bar readable over the hero's art. */
private val StatusBarScrim = Brush.verticalGradient(0f to PlusPalette.hero, 0.4f to PlusPalette.hero, 1f to PlusPalette.hero.copy(alpha = 0f))

/** Large text stops growing here, so a plan card still fits the screen. */
private const val MAX_FONT_SCALE = 1.3f

/**
 * The Busu+ paywall (BUSU-59): a purple hero of what Busu+ adds, the plans side
 * by side with Continue inside each, what stays free, the maker and the small
 * print. [PlusPaywallPresenter] puts it up full screen and keeps its [model].
 */
@Composable
fun PlusPaywall(
    store: PlusStore,
    model: PlusPaywallModel,
    onClose: () -> Unit,
    onUseGoldIcon: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    BackHandler { if (!model.isBusy) onClose() }

    val density = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(density.density, min(density.fontScale, MAX_FONT_SCALE))) {
        AnimatedContent(
            targetState = model.phase as? PaywallPhase.Thanks,
            modifier = modifier.background(Busu.colors.screen),
            transitionSpec = { fadeIn(DS.Motion.fade()) togetherWith fadeOut(DS.Motion.fade()) },
            label = "paywall phase",
        ) { thanks ->
            if (thanks != null) {
                LaunchedEffect(Unit) { haptics.performHapticFeedback(HapticFeedbackType.Confirm) }
                PlusThanksScreen(
                    plan = thanks.plan,
                    endsRenewal = thanks.endsRenewal,
                    onDone = onClose,
                    onUseGoldIcon = {
                        onUseGoldIcon()
                        onClose()
                    },
                )
            } else {
                PaywallPage(store, model, onClose)
            }
        }
    }
    model.notice?.let { NoticeDialog(it, onDismiss = { model.notice = null }) }
}

@Composable
private fun PaywallPage(store: PlusStore, model: PlusPaywallModel, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    val activity = LocalActivity.current
    val access by store.access.collectAsStateWithLifecycle()
    val offers = rememberPlusOffers(store)
    val plans = rememberPagerState(
        initialPage = offers.indexOfFirst { it.plan == model.openingPlan }.coerceAtLeast(0),
    ) { offers.size }
    val giftLastDay = model.giftLastDay(access)
    val scroll = rememberScrollState()
    var fold by remember { mutableStateOf(PlusFold()) }
    var heroHeight by remember { mutableFloatStateOf(0f) }
    var yearlyCardHeight by remember { mutableFloatStateOf(0f) }
    val topInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val density = LocalDensity.current.density

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val heroScale = min(maxWidth / HeroArtWidth, 1f)
        val artHeight = HeroArtHeight.value * heroScale
        val screenHeight = maxHeight.value
        val cardWidth = max(maxWidth - CardsMargin - DS.Space.m - CardPeek, MinCardWidth)

        // tightens the first screen until the yearly card fits above the fold
        LaunchedEffect(screenHeight, heroHeight, yearlyCardHeight, artHeight) {
            if (heroHeight <= 0f || yearlyCardHeight <= 0f) return@LaunchedEffect
            val fitting = PlusFold.fitting(
                screen = screenHeight,
                roomyHero = heroHeight + fold.heroSaving(artHeight),
                roomyCard = yearlyCardHeight + fold.cardSaving,
                artHeight = artHeight,
            )
            // a hundredth is rounding, not a new layout
            if (abs(fitting.squeeze - fold.squeeze) > 0.01f) fold = fitting
        }

        // the scroll offset at which the slide's title reaches the bar
        val titleUnderBar = with(LocalDensity.current) { (artHeight.dp * fold.artScale - topInset - BarHeight).toPx() }
        val isCovered by remember(titleUnderBar) { derivedStateOf { scroll.value > titleUnderBar } }
        val isScrolled by remember { derivedStateOf { scroll.value > 0 } }
        StatusBarIcons(light = !isCovered || Busu.colors.isDark)

        Column(Modifier.fillMaxSize().verticalScroll(scroll)) {
            val underDots = fold.heroBottom.dp - CardsOverlap
            Column(
                Modifier
                    .fillMaxWidth()
                    .heroBackdrop(fadeTopFromBottom = underDots - HeroFadeLead)
                    .onSizeChanged { heroHeight = it.height / density },
            ) {
                PlusHeroCarousel(
                    artScale = heroScale * fold.artScale,
                    barHeight = topInset + BarHeight,
                    fold = fold,
                    opening = model.openingSlide,
                )
                Spacer(Modifier.height(underDots))
            }
            Plans(
                pager = plans,
                offers = offers,
                model = model,
                fold = fold,
                cardWidth = cardWidth,
                onYearlyCardHeight = { yearlyCardHeight = it },
                onContinue = { plan -> activity?.let { model.purchase(it, plan, access) } },
            )
            SmallPrint(giftLastDay, renews = offers.getOrNull(plans.currentPage)?.plan != PlusPlan.LIFETIME)
            Maker()
            Footer(
                enabled = !model.isBusy,
                showsManage = access is PlusAccess.Subscribed,
                onBackToPlans = { scope.launch { scroll.animateScrollTo(0) } },
                onRestore = model::restore,
            )
        }
        TopBar(isScrolled, isCovered, giftLastDay, model.isBusy, onClose)
    }
}

/**
 * The hero's purple, flat down to [fadeTopFromBottom] above the hero's bottom,
 * then eased (smoothstep) into the page's background past the hero, behind the
 * plan cards. A drawing only: the hero's measured height doesn't change.
 */
@Composable
private fun Modifier.heroBackdrop(fadeTopFromBottom: Dp): Modifier {
    val screen = Busu.colors.screen
    val stops = remember(screen) {
        (0..HERO_FADE_STEPS).map { step ->
            val t = step.toFloat() / HERO_FADE_STEPS
            t to screen.copy(alpha = t * t * (3 - 2 * t))
        }.toTypedArray()
    }
    return drawWithCache {
        val fadeTop = size.height - fadeTopFromBottom.toPx()
        val fadeHeight = HeroFadeHeight.toPx()
        val fade = Brush.verticalGradient(*stops, startY = fadeTop, endY = fadeTop + fadeHeight)
        onDrawBehind {
            drawRect(PlusPalette.hero, size = Size(size.width, fadeTop + fadeHeight))
            drawRect(fade, topLeft = Offset(0f, fadeTop), size = Size(size.width, fadeHeight))
        }
    }
}

/** White status bar icons over the purple hero, the theme's once the page scrolls under the bar. */
@Composable
private fun StatusBarIcons(light: Boolean) {
    val window = LocalActivity.current?.window ?: return
    val view = LocalView.current
    val isDark = Busu.colors.isDark
    DisposableEffect(window, view, light, isDark) {
        val bars = WindowCompat.getInsetsController(window, view)
        bars.isAppearanceLightStatusBars = !light
        onDispose { bars.isAppearanceLightStatusBars = !isDark }
    }
}

@Composable
private fun Plans(
    pager: PagerState,
    offers: List<PlusOffer>,
    model: PlusPaywallModel,
    fold: PlusFold,
    cardWidth: Dp,
    onYearlyCardHeight: (Float) -> Unit,
    onContinue: (PlusPlan) -> Unit,
) {
    val density = LocalDensity.current.density
    LaunchedEffect(pager, offers) {
        snapshotFlow { pager.settledPage }.drop(1).collect { page -> offers.getOrNull(page)?.let { model.selected(it.plan) } }
    }
    val buying = (model.phase as? PaywallPhase.Purchasing)?.plan
    HorizontalPager(
        state = pager,
        pageSize = PageSize.Fixed(cardWidth),
        contentPadding = PaddingValues(horizontal = CardsMargin),
        pageSpacing = DS.Space.m,
        verticalAlignment = Alignment.Top,
        beyondViewportPageCount = offers.size,
        userScrollEnabled = buying == null,
    ) { page ->
        val offer = offers[page]
        PlusPlanCard(
            offer = offer,
            status = when (buying) {
                null -> PlanCardStatus.READY
                offer.plan -> PlanCardStatus.PURCHASING
                else -> PlanCardStatus.WAITING
            },
            onContinue = { onContinue(offer.plan) },
            fold = fold,
            modifier = if (offer.plan == PlusPlan.YEARLY) {
                Modifier.onSizeChanged { onYearlyCardHeight(it.height / density) }
            } else {
                Modifier
            },
        )
    }
}

@Composable
private fun SmallPrint(giftLastDay: Instant?, renews: Boolean) {
    val renewalAlpha by animateFloatAsState(if (renews) 1f else 0f, tween(DS.Motion.QuickMillis, easing = EaseOut), label = "renewal note")
    val secondary = MaterialTheme.colorScheme.onSurfaceVariant
    val strong = SpanStyle(color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.ExtraBold)
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = stringResource(R.string.plus_renewal_note),
            style = plusType(13, FontWeight.SemiBold),
            color = secondary,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .padding(top = DS.Space.card)
                .padding(horizontal = 32.dp)
                .graphicsLayer { alpha = renewalAlpha }
                .then(if (renews) Modifier else Modifier.clearAndSetSemantics {}),
        )
        if (giftLastDay != null) {
            Row(
                modifier = Modifier
                    .padding(top = DS.Space.card)
                    .padding(horizontal = 28.dp)
                    .fillMaxWidth()
                    .background(PlusPalette.colors.chip, RoundedCornerShape(DS.Radii.card))
                    .padding(horizontal = DS.Space.card, vertical = DS.Space.m),
                horizontalArrangement = Arrangement.spacedBy(DS.Space.s),
            ) {
                Icon(PlusIcons.Gift, contentDescription = null, tint = PlusPalette.colors.accent, modifier = Modifier.size(20.dp))
                Text(
                    text = emphasized(stringResource(R.string.plus_gift_note, dayText(giftLastDay)), strong),
                    style = plusType(15, FontWeight.SemiBold),
                    color = secondary,
                )
            }
        }
        Text(
            text = emphasized(stringResource(R.string.plus_stays_free), strong),
            style = plusType(16, FontWeight.Bold),
            color = secondary,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 28.dp).padding(horizontal = 40.dp),
        )
    }
}

@Composable
private fun Maker() {
    val accent = PlusPalette.colors.accent
    Column(Modifier.padding(top = 72.dp).padding(horizontal = DS.Space.xl)) {
        Image(
            painter = painterResource(PlusBusArt.SIDE.drawable),
            contentDescription = null,
            contentScale = ContentScale.FillWidth,
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            text = stringResource(R.string.plus_maker_kicker),
            style = plusType(15),
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(top = 26.dp),
        )
        Text(
            text = stringResource(R.string.plus_maker_title),
            style = plusType(28).copy(lineHeight = 32.sp),
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(top = 6.dp, bottom = 10.dp).semantics { heading() },
        )
        Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            Icon(PlusIcons.Heart, contentDescription = null, tint = accent, modifier = Modifier.padding(top = 2.dp).size(16.dp))
            Text(stringResource(R.string.plus_maker_line), style = plusType(15, FontWeight.Bold), color = accent)
        }
    }
}

@Composable
private fun Footer(enabled: Boolean, showsManage: Boolean, onBackToPlans: () -> Unit, onRestore: () -> Unit) {
    val context = LocalContext.current
    val site = stringResource(R.string.settings_site_url)
    Column(
        modifier = Modifier
            .padding(top = 34.dp, bottom = 56.dp)
            .padding(horizontal = DS.Space.xl)
            .navigationBarsPadding(),
        verticalArrangement = Arrangement.spacedBy(DS.Space.xs),
    ) {
        FooterRow(PlusIcons.ArrowUp, R.string.plus_back_to_plans, enabled, onBackToPlans, tint = PlusPalette.colors.accent)
        FooterRow(PlusIcons.Restore, R.string.plus_restore, enabled, onRestore)
        if (showsManage) {
            FooterRow(PlusIcons.Card, R.string.plus_manage_subscription, enabled, onClick = {
                Telemetry.track(AnalyticsEvent.ManageSubscriptionOpened)
                context.openUrl(Plus.manageSubscriptionUrl(context.packageName))
            })
        }
        FooterRow(SettingsIcons.Shield, R.string.plus_privacy, enabled, onClick = { context.openUrl("$site/privacy") })
        FooterRow(SettingsIcons.Document, R.string.plus_terms, enabled, onClick = { context.openUrl("$site/terms") })
    }
}

@Composable
private fun FooterRow(
    icon: ImageVector,
    title: Int,
    enabled: Boolean,
    onClick: () -> Unit,
    tint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(DS.Radii.pill))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .heightIn(min = 46.dp),
        horizontalArrangement = Arrangement.spacedBy(DS.Space.m),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(24.dp))
        Text(stringResource(title), style = plusType(17, FontWeight.SemiBold), color = tint)
    }
}

/**
 * The Busu+ lockup and the close button, floating over the hero on a dark tint
 * and on the card surface once the page scrolls under them. The hero's purple
 * sits behind the status bar, and behind the whole bar while the art passes under it.
 */
@Composable
private fun TopBar(isScrolled: Boolean, isCovered: Boolean, giftLastDay: Instant?, isBusy: Boolean, onClose: () -> Unit) {
    val fade = DS.Motion.fade<Color>()
    val heroTint by animateFloatAsState(if (isScrolled) 1f else 0f, DS.Motion.fade(), label = "bar hero backdrop")
    val backdrop by animateFloatAsState(if (isCovered) 1f else 0f, DS.Motion.fade(), label = "bar backdrop")
    val surface by animateColorAsState(if (isCovered) Busu.colors.cardInterior else PlusPalette.onHeroControl, fade, label = "bar surface")
    val hairline by animateColorAsState(if (isCovered) Busu.colors.cardBorder else Color.Transparent, fade, label = "bar hairline")
    val ink by animateColorAsState(if (isCovered) MaterialTheme.colorScheme.onSurface else Color.White, fade, label = "bar ink")
    Box {
        Box(Modifier.matchParentSize().background(StatusBarScrim))
        Box(Modifier.matchParentSize().alpha(heroTint).background(PlusPalette.hero))
        Box(Modifier.matchParentSize().alpha(backdrop).background(Busu.colors.screen))
        Row(
            modifier = Modifier.statusBarsPadding().height(BarHeight).fillMaxWidth().padding(horizontal = DS.Space.l),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier
                    .height(BarControlSize)
                    .background(surface, CircleShape)
                    .border(1.dp, hairline, CircleShape)
                    .padding(horizontal = DS.Space.m)
                    .semantics(mergeDescendants = true) { heading() },
                horizontalArrangement = Arrangement.spacedBy(DS.Space.s),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PlusLockup(ink)
                if (giftLastDay != null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(PlusIcons.Gift, contentDescription = null, tint = ink, modifier = Modifier.size(14.dp))
                        Text(stringResource(R.string.plus_gift_chip, dayText(giftLastDay, "dMMM")), style = plusType(13), color = ink)
                    }
                }
            }
            Box(
                modifier = Modifier
                    .size(BarControlSize)
                    .alpha(if (isBusy) 0.35f else 1f)
                    .clip(CircleShape)
                    .background(surface)
                    .border(1.dp, hairline, CircleShape)
                    .clickable(enabled = !isBusy, role = Role.Button, onClick = onClose),
                contentAlignment = Alignment.Center,
            ) {
                Icon(PlusIcons.Close, contentDescription = stringResource(R.string.plus_close), tint = ink, modifier = Modifier.size(20.dp))
            }
        }
    }
}

@Composable
private fun NoticeDialog(notice: PaywallNotice, onDismiss: () -> Unit) {
    val (title, message) = when (notice) {
        PaywallNotice.PURCHASE_FAILED ->
            stringResource(R.string.plus_notice_failed_title) to stringResource(R.string.plus_notice_failed_message)
        PaywallNotice.PURCHASE_PENDING ->
            stringResource(R.string.plus_notice_pending_title) to stringResource(R.string.plus_notice_pending_message)
        PaywallNotice.RESTORED ->
            stringResource(R.string.plus_notice_restored_title) to stringResource(R.string.plus_notice_restored_message)
        PaywallNotice.NOTHING_TO_RESTORE ->
            stringResource(R.string.plus_notice_nothing_title) to stringResource(R.string.plus_notice_nothing_message)
        PaywallNotice.RESTORE_FAILED ->
            stringResource(R.string.plus_notice_restore_failed_title) to stringResource(R.string.plus_notice_restore_failed_message)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(message) },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.ok)) } },
    )
}
