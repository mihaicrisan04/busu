package com.mihaicrisan.busucluj.feature.onboarding

import android.app.Activity
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.mihaicrisan.busucluj.R
import com.mihaicrisan.busucluj.appGraph
import com.mihaicrisan.busucluj.design.Busu
import com.mihaicrisan.busucluj.design.DS
import com.mihaicrisan.busucluj.design.PrimaryButton
import com.mihaicrisan.busucluj.feature.plus.AddWidgetGuideHost
import com.mihaicrisan.busucluj.feature.plus.AddWidgetState
import com.mihaicrisan.busucluj.feature.plus.rememberAddWidgetState
import com.mihaicrisan.busucluj.location.LocationPermissions
import com.mihaicrisan.busucluj.location.hasLocationPermission
import com.mihaicrisan.busucluj.plus.PaywallHistoryStore
import com.mihaicrisan.busucluj.plus.PaywallScheduler
import com.mihaicrisan.busucluj.plus.Plus
import com.mihaicrisan.busucluj.plus.PlusAccess
import com.mihaicrisan.busucluj.telemetry.AnalyticsEvent
import com.mihaicrisan.busucluj.telemetry.Telemetry
import java.time.Instant
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

/** The onboarding's pages in order; the gift page only while the launch gift runs. */
private enum class OnboardingStep { HELLO, STOP, TIMETABLES, LOCATION, USAGE, GIFT }

/** Where the location permission stands in this flow. */
private enum class LocationAnswer { NOT_ASKED, GRANTED, DENIED }

/**
 * First run: the maker's hello, a stop, timetables, the location primer that
 * fires the system dialog, the usage data choice and, while the launch gift
 * runs, the Busu+ gift. Only the last page's CTA finishes it; the host is what
 * flips the onboarded flag. Each page's entrance plays once; nothing loops.
 */
@Composable
fun OnboardingScreen(onDone: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val addWidget = rememberAddWidgetState()
    // decided once, so the gift ending or a restored purchase mid-flow can't pull the page out from under the user
    val giftUntil by rememberSaveable {
        mutableStateOf((context.appGraph.plus.access.value as? PlusAccess.Gift)?.until?.toEpochMilli())
    }
    val steps = OnboardingStep.entries.filter { it != OnboardingStep.GIFT || giftUntil != null }
    val locationPage = steps.indexOf(OnboardingStep.LOCATION)
    var answer by rememberSaveable { mutableStateOf(activity.locationAnswer(context)) }
    // on for a first run; a replay starts from the choice already made
    var shareUsageData by rememberSaveable { mutableStateOf(Telemetry.choice ?: true) }
    // nothing past Location until it's answered, so swiping can't skip the primer
    val pagerState = rememberPagerState(pageCount = { if (answer == LocationAnswer.NOT_ASKED) locationPage + 1 else steps.size })
    val page = pagerState.currentPage
    val step = steps[page]

    LifecycleResumeEffect(Unit) {
        // the user may have changed it in the system settings
        if (context.hasLocationPermission()) {
            answer = LocationAnswer.GRANTED
        } else if (answer == LocationAnswer.GRANTED) {
            answer = activity.locationAnswer(context)
        }
        onPauseOrDispose {}
    }
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.currentPage }.drop(1).collect { haptics.performHapticFeedback(HapticFeedbackType.SegmentTick) }
    }
    BackHandler(enabled = page > 0) { scope.launch { pagerState.animateScrollToPage(page - 1) } }

    fun showPage(index: Int) {
        scope.launch { pagerState.animateScrollToPage(index) }
    }

    val requestLocation = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        when {
            result.values.any { it } -> {
                answer = LocationAnswer.GRANTED
                // on once the dialog has gone
                scope.launch {
                    delay(DialogExitMillis)
                    if (pagerState.currentPage == locationPage) pagerState.animateScrollToPage(locationPage + 1)
                }
            }
            // denied: the page turns into "Location is off"; an empty result is a dialog that never answered
            result.isNotEmpty() -> answer = LocationAnswer.DENIED
        }
    }

    fun finish() {
        haptics.performHapticFeedback(HapticFeedbackType.Confirm)
        Telemetry.setEnabled(shareUsageData)
        Telemetry.track(AnalyticsEvent.OnboardingCompleted(locationGranted = context.hasLocationPermission()))
        PaywallHistoryStore.update { PaywallScheduler().recordOnboarded(it, Instant.now()) }
        onDone()
    }

    fun advance() {
        when {
            step == steps.last() -> finish()
            step == OnboardingStep.LOCATION && answer == LocationAnswer.NOT_ASKED -> requestLocation.launch(LocationPermissions)
            else -> showPage(page + 1)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Busu.colors.screen)
            .systemBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        SkipBar(visible = step < OnboardingStep.LOCATION, onSkip = { showPage(locationPage) })

        HorizontalPager(state = pagerState, modifier = Modifier.weight(1f)) { index ->
            val active = pagerState.settledPage == index
            when (steps[index]) {
                OnboardingStep.HELLO -> HelloPage(active)
                OnboardingStep.STOP -> StopPage(active)
                OnboardingStep.TIMETABLES -> TimetablesPage(active)
                OnboardingStep.LOCATION -> LocationPage(active, isOff = answer == LocationAnswer.DENIED)
                OnboardingStep.USAGE -> UsagePage(active, shareUsageData, onShareUsageDataChange = { shareUsageData = it })
                OnboardingStep.GIFT -> giftUntil?.let { GiftPage(active, lastDay = Plus.giftLastDay(Instant.ofEpochMilli(it))) }
            }
        }

        // the gap sits outside the pages, so a page that scrolls never runs into the dots
        PageDots(page = page, count = steps.size, modifier = Modifier.padding(vertical = DS.Space.xl))

        Column(
            modifier = Modifier.padding(horizontal = DS.Space.xl, vertical = DS.Space.m),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(DS.Space.xs),
        ) {
            PrimaryAction(
                label = stringResource(if (step == steps.last()) R.string.onboarding_get_started else R.string.onboarding_continue),
                onClick = ::advance,
            )
            AddWidgetLink(visible = step == OnboardingStep.GIFT, state = addWidget)
        }
    }
    AddWidgetGuideHost(addWidget)
}

/**
 * "Add a widget" (or "How to add a widget") under the CTA on the gift page. The
 * slot keeps its height on every page so the CTA never moves; the link only
 * exists on the gift page, so TalkBack can't land on it anywhere else.
 */
@Composable
private fun AddWidgetLink(visible: Boolean, state: AddWidgetState) {
    Box(Modifier.height(40.dp), contentAlignment = Alignment.Center) {
        AnimatedVisibility(visible = visible, enter = fadeIn(DS.Motion.fade()), exit = fadeOut(DS.Motion.fade())) {
            TextButton(onClick = state::open) {
                Text(
                    text = state.label,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

/** Granted, denied before (Android would show its rationale), or not asked yet. */
private fun Activity?.locationAnswer(context: Context): LocationAnswer = when {
    context.hasLocationPermission() -> LocationAnswer.GRANTED
    this != null && LocationPermissions.any { ActivityCompat.shouldShowRequestPermissionRationale(this, it) } -> LocationAnswer.DENIED
    else -> LocationAnswer.NOT_ASKED
}

/** Skip on the first pages, faded out after them; the bar keeps its height. */
@Composable
private fun SkipBar(visible: Boolean, onSkip: () -> Unit) {
    val alpha by animateFloatAsState(if (visible) 1f else 0f, DS.Motion.fade(), label = "skip")
    Row(
        modifier = Modifier.fillMaxWidth().height(48.dp).padding(horizontal = DS.Space.m),
        horizontalArrangement = Arrangement.End,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextButton(
            onClick = onSkip,
            enabled = visible,
            modifier = Modifier.alpha(alpha).then(if (visible) Modifier else Modifier.clearAndSetSemantics {}),
        ) {
            Text(
                text = stringResource(R.string.onboarding_skip),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun PageDots(page: Int, count: Int, modifier: Modifier = Modifier) {
    val label = stringResource(R.string.onboarding_page_indicator, page + 1, count)
    Row(
        modifier = modifier.semantics { contentDescription = label },
        horizontalArrangement = Arrangement.spacedBy(DS.Space.s),
    ) {
        repeat(count) { index ->
            val active = index == page
            val width by animateDpAsState(if (active) 26.dp else 8.dp, DS.Motion.snappy(), label = "dot")
            Box(
                Modifier
                    .size(width = width, height = 8.dp)
                    .background(
                        if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                        CircleShape,
                    ),
            )
        }
    }
}

/** Flat solid CTA with a forward arrow; the label crossfades when it changes. */
@Composable
private fun PrimaryAction(label: String, onClick: () -> Unit) {
    PrimaryButton(onClick = onClick) {
        Crossfade(targetState = label, animationSpec = DS.Motion.fade(), label = "cta") {
            Text(text = it, style = MaterialTheme.typography.titleLarge)
        }
        Icon(OnboardingIcons.ArrowForward, contentDescription = null, modifier = Modifier.size(20.dp))
    }
}

/** How long the system permission dialog takes to leave before the next page slides in. */
private const val DialogExitMillis = 300L
