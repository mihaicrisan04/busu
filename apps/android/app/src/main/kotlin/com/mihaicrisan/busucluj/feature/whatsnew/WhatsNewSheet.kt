package com.mihaicrisan.busucluj.feature.whatsnew

import android.content.Intent
import android.os.Build
import android.view.accessibility.AccessibilityManager
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mihaicrisan.busucluj.R
import com.mihaicrisan.busucluj.appGraph
import com.mihaicrisan.busucluj.design.BusuBottomSheet
import com.mihaicrisan.busucluj.design.CtaShape
import com.mihaicrisan.busucluj.design.DS
import com.mihaicrisan.busucluj.design.PrimaryButton
import com.mihaicrisan.busucluj.design.SecondaryButton
import com.mihaicrisan.busucluj.design.SettingsIcons
import com.mihaicrisan.busucluj.design.rememberAnimationsEnabled
import com.mihaicrisan.busucluj.devtools.WhatsNewDebug
import com.mihaicrisan.busucluj.devtools.WhatsNewTuneButton
import com.mihaicrisan.busucluj.feature.onboarding.OnboardingIcons
import com.mihaicrisan.busucluj.feature.plus.AddWidgetGuideHost
import com.mihaicrisan.busucluj.feature.plus.AddWidgetState
import com.mihaicrisan.busucluj.feature.plus.rememberAddWidgetState
import com.mihaicrisan.busucluj.feature.schedules.BusuIcons
import com.mihaicrisan.busucluj.plus.PaywallHistoryStore
import com.mihaicrisan.busucluj.plus.PaywallScheduler
import com.mihaicrisan.busucluj.plus.PaywallTrigger
import com.mihaicrisan.busucluj.plus.PlusAccess
import com.mihaicrisan.busucluj.telemetry.AnalyticsEvent
import com.mihaicrisan.busucluj.telemetry.Telemetry
import com.mihaicrisan.busucluj.ui.AppRequests
import java.time.Instant
import kotlinx.coroutines.launch

/**
 * After an update, or from Settings → About: one item per page in a Material
 * bottom sheet as tall as its tallest page (BUSU-25, BUSU-139). Pills jump
 * between items and fill once as each is first read, while its graphic plays
 * its one beat; a fill that runs out turns to the next item, except under
 * TalkBack or Remove animations and on the last. A secondary action per item,
 * Continue to walk forward, Got it on the last. The copy reads as the gift,
 * after it or bought, by [access] when it appears. Debug builds carry a tune
 * button that opens the knobs. Twin of iOS `WhatsNewSheet`.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WhatsNewSheet(content: WhatsNewContent, access: PlusAccess, onDismiss: () -> Unit) {
    val tuning by WhatsNewDebug.tuning.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val paywall = context.appGraph.paywall
    val language = LocalConfiguration.current.locales[0].language
    val animate = rememberAnimationsEnabled()
    val exploring by rememberTouchExploration()
    val haptics = LocalHapticFeedback.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val changelog = stringResource(R.string.settings_site_url) + "/changelog"
    val addWidget = rememberAddWidgetState()

    val variant = remember(content) { tuning.variant ?: WhatsNewVariant.of(access) }
    val pages = remember(content, variant) { content.items.map { it.resolved(variant, canSell = paywall.isAvailable) } }
    val autoplay = rememberSaveable(content, saver = WhatsNewAutoplay.saver(pages.size)) { WhatsNewAutoplay(pages.size, tuning.startItem) }
    val selection = autoplay.selection
    val session = remember(content) { WhatsNewSession() }
    // each item's tab fill, 0 to 1; it plays once, and its graphic's beat lands partway
    val fills = remember(pages.size) { List(pages.size) { Animatable(0f) } }
    val fillMillis = rememberFillMillis(tuning.fillMillis)
    val beatAt = tuning.beatAtMillis.toFloat() / tuning.fillMillis.coerceAtLeast(1)
    val beats = remember(fills, beatAt) { fills.map { fill -> derivedStateOf { fill.value >= beatAt } } }
    var touching by remember { mutableStateOf(false) }
    val settled by remember(sheetState) {
        derivedStateOf { sheetState.currentValue == SheetValue.Expanded && sheetState.targetValue == SheetValue.Expanded }
    }
    val held = touching || exploring || !settled

    fun complete(index: Int) {
        autoplay.complete(index)
        fills.getOrNull(index)?.let { scope.launch { it.snapTo(1f) } }
    }

    fun select(index: Int, byHand: Boolean = true) {
        val left = selection
        if (!autoplay.select(index, byHand)) return
        if (byHand) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
        complete(left)
    }

    /** Hides the sheet, then hands over: a modal sheet is its own window, so whatever comes next must wait for it to go. */
    fun close(then: () -> Unit = {}) {
        scope.launch { sheetState.hide() }.invokeOnCompletion {
            onDismiss()
            then()
        }
    }

    fun perform(action: WhatsNewAction) {
        Telemetry.track(AnalyticsEvent.WhatsNewActionTapped(content.version, action.event))
        // nothing turns the page behind the guide, the search or the paywall
        complete(selection)
        when (action) {
            WhatsNewAction.ADD_WIDGET -> addWidget.open()
            WhatsNewAction.FIND_STATION -> close(AppRequests::openStationSearch)
            WhatsNewAction.PAYWALL -> close {
                if (paywall.present(PaywallTrigger.WHATS_NEW) != null) {
                    PaywallHistoryStore.update { PaywallScheduler().recordShown(PaywallTrigger.WHATS_NEW, it, Instant.now()) }
                }
            }
        }
    }

    LaunchedEffect(content) { WhatsNewStore.didShow(content, variant) }
    DisposableEffect(session) { onDispose { WhatsNewStore.didDismiss(content.version, session.furthest, session.finished) } }
    LaunchedEffect(selection) {
        if (session.viewed.add(selection)) {
            session.furthest = maxOf(session.furthest, selection)
            pages.getOrNull(selection)?.let { WhatsNewStore.didView(it, selection, content.version, auto = !autoplay.turnedByHand) }
        }
    }
    // the current item fills from where it stands, then turns the page (WhatsNewAutoplay); a finger anywhere on
    // the sheet pauses it, and Remove animations lands it full
    LaunchedEffect(selection, held, animate, fillMillis) {
        val fill = fills.getOrNull(selection) ?: return@LaunchedEffect
        when {
            !animate -> complete(selection)
            autoplay.hasPlayed(selection) -> autoplay.turnIfDue(held)
            !touching -> {
                fill.animateTo(1f, tween(((1f - fill.value) * fillMillis).toInt(), easing = LinearEasing))
                autoplay.ranOut(selection, held)
            }
        }
    }

    BusuBottomSheet(onDismissRequest = onDismiss, modifier = Modifier.watchTouches { touching = it }, sheetState = sheetState) {
        BoxWithConstraints {
            val density = LocalDensity.current
            val natural = (maxWidth - SidePadding * 2) * (GraphicCanvas.height / GraphicCanvas.width)
            // the sheet without the graphic, measured: the graphic gives way first when the sheet would outgrow the screen
            var rest by remember { mutableStateOf(0.dp) }
            val graphicHeight = if (rest == 0.dp) natural else minOf(natural, maxOf(MinGraphicHeight, maxHeight - rest))
            Column(
                Modifier
                    .verticalScroll(rememberScrollState())
                    .onSizeChanged { rest = with(density) { it.height.toDp() } - graphicHeight }
                    .padding(horizontal = SidePadding)
                    .padding(top = 14.dp, bottom = 36.dp),
            ) {
                Header(onChangelog = {
                    Telemetry.track(AnalyticsEvent.WhatsNewChangelogOpened(content.version))
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, changelog.toUri())) }
                })
                WhatsNewTabs(
                    labels = pages.map { it.tab.text(language) },
                    selection = selection,
                    progress = { fills.getOrNull(selection)?.value ?: 0f },
                    animate = animate,
                    onSelect = ::select,
                    modifier = Modifier.padding(top = Gap),
                )
                WhatsNewPager(
                    pages = pages,
                    language = language,
                    selection = selection,
                    beat = { beats.getOrNull(it)?.value == true },
                    graphicHeight = graphicHeight,
                    animate = animate,
                    onSelect = ::select,
                    modifier = Modifier.padding(top = Gap),
                )
                Actions(
                    action = pages.getOrNull(selection)?.action,
                    isLast = selection >= pages.lastIndex,
                    addWidget = addWidget,
                    onAction = ::perform,
                    onPrimary = {
                        if (selection >= pages.lastIndex) {
                            session.finished = true
                            close()
                        } else {
                            select(selection + 1)
                        }
                    },
                    modifier = Modifier.padding(top = Gap),
                )
            }
            WhatsNewTuneButton(Modifier.align(Alignment.TopEnd).padding(end = DS.Space.s))
        }
    }
    AddWidgetGuideHost(addWidget)
}

private val SidePadding = 20.dp
private val Gap = 20.dp
private val MinGraphicHeight = 200.dp
private val ButtonHeight = 52.dp

/** Whether TalkBack (or another screen reader) is exploring by touch, kept current. */
@Composable
private fun rememberTouchExploration(): State<Boolean> {
    val context = LocalContext.current
    val manager = remember(context) { context.getSystemService(AccessibilityManager::class.java) }
    val exploring = remember(manager) { mutableStateOf(manager?.isTouchExplorationEnabled == true) }
    DisposableEffect(manager) {
        val listener = AccessibilityManager.TouchExplorationStateChangeListener { exploring.value = it }
        manager?.addTouchExplorationStateChangeListener(listener)
        onDispose { manager?.removeTouchExplorationStateChangeListener(listener) }
    }
    return exploring
}

/** The fill's length, stretched to Settings → Accessibility → Time to take action where the reader set one. */
@Composable
private fun rememberFillMillis(fillMillis: Int): Int {
    val context = LocalContext.current
    return remember(context, fillMillis) {
        val manager = context.getSystemService(AccessibilityManager::class.java)
        if (manager == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            fillMillis
        } else {
            manager.getRecommendedTimeoutMillis(fillMillis, AccessibilityManager.FLAG_CONTENT_TEXT)
        }
    }
}

/** Reports a finger resting anywhere on the area, without taking the touch from what's under it. */
private fun Modifier.watchTouches(onTouch: (Boolean) -> Unit): Modifier = pointerInput(Unit) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        onTouch(true)
        try {
            do {
                val event = awaitPointerEvent(PointerEventPass.Initial)
            } while (event.changes.any { it.pressed })
        } finally {
            onTouch(false)
        }
    }
}

/** One presentation, for its analytics. */
private class WhatsNewSession {
    val viewed = mutableSetOf<Int>()
    var furthest = 0
    var finished = false
}

@Composable
private fun Header(onChangelog: () -> Unit) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = stringResource(R.string.whats_new_title),
            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold),
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            text = stringResource(R.string.whats_new_all_changes),
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .clickable(role = Role.Button, onClick = onChangelog)
                .padding(horizontal = DS.Space.s, vertical = DS.Space.xs),
        )
    }
}

/** The item's secondary action in a slot that keeps its height without one, then Continue, or Got it on the last item. */
@Composable
private fun Actions(
    action: WhatsNewAction?,
    isLast: Boolean,
    addWidget: AddWidgetState,
    onAction: (WhatsNewAction) -> Unit,
    onPrimary: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(DS.Space.m)) {
        Crossfade(action, Modifier.fillMaxWidth().height(ButtonHeight), label = "secondary") { shown ->
            if (shown != null) {
                SecondaryButton(onClick = { onAction(shown) }, height = ButtonHeight) {
                    val (icon, label) = when (shown) {
                        WhatsNewAction.ADD_WIDGET -> SettingsIcons.Widgets to addWidget.label
                        WhatsNewAction.FIND_STATION -> BusuIcons.Search to stringResource(R.string.whats_new_find_station)
                        WhatsNewAction.PAYWALL -> null to stringResource(R.string.plus_see_plans)
                    }
                    if (icon != null) Icon(icon, contentDescription = null, modifier = Modifier.size(ButtonIcon))
                    Text(label, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                }
            }
        }
        PrimaryButton(onClick = onPrimary, shape = CtaShape.Capsule, height = ButtonHeight) {
            Crossfade(isLast, label = "primary") { last ->
                Row(horizontalArrangement = Arrangement.spacedBy(DS.Space.s), verticalAlignment = Alignment.CenterVertically) {
                    val style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    if (last) {
                        Text(stringResource(R.string.whats_new_got_it), style = style)
                    } else {
                        Text(stringResource(R.string.whats_new_continue), style = style)
                        Icon(OnboardingIcons.ArrowForward, contentDescription = null, modifier = Modifier.size(ButtonIcon))
                    }
                }
            }
        }
    }
}

private val ButtonIcon: Dp = 18.dp
