package com.mihaicrisan.busucluj.feature.onboarding

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.mihaicrisan.busucluj.R
import com.mihaicrisan.busucluj.design.Busu
import com.mihaicrisan.busucluj.design.BusuTheme
import com.mihaicrisan.busucluj.design.DS
import com.mihaicrisan.busucluj.telemetry.AnalyticsEvent
import com.mihaicrisan.busucluj.telemetry.Telemetry
import kotlinx.coroutines.launch

private const val PAGE_COUNT = 4

private val LocationPermissions = arrayOf(
    Manifest.permission.ACCESS_FINE_LOCATION,
    Manifest.permission.ACCESS_COARSE_LOCATION,
)

/**
 * First run: the app identity, the live map, schedules and favourites, then a
 * location primer that explains the value before firing the real system prompt.
 * The last page also asks for usage data, so Skip lands there instead of
 * leaving: nothing is sent before that choice. Whatever the user answers, the
 * flow ends in [onDone]; the host is what flips the onboarded flag.
 */
@Composable
fun OnboardingScreen(onDone: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pagerState = rememberPagerState(pageCount = { PAGE_COUNT })
    var granted by remember { mutableStateOf(context.hasLocationPermission()) }
    var shareUsageData by rememberSaveable { mutableStateOf(true) }

    fun finish() {
        Telemetry.setEnabled(shareUsageData)
        Telemetry.track(AnalyticsEvent.OnboardingCompleted(locationGranted = granted))
        onDone()
    }

    val requestLocation = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { result ->
        granted = result.values.any { it }
        finish()
    }

    val page = pagerState.currentPage
    val onLocationPage = page == PAGE_COUNT - 1

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Busu.colors.screen)
            .systemBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        SkipBar(
            visible = !onLocationPage,
            onSkip = { scope.launch { pagerState.animateScrollToPage(PAGE_COUNT - 1) } },
        )

        HorizontalPager(state = pagerState, modifier = Modifier.weight(1f)) { index ->
            when (index) {
                0 -> WelcomePage(active = page == 0)
                1 -> LivePage(active = page == 1)
                2 -> SchedulesPage(active = page == 2)
                else -> LocationPage(
                    active = page == 3,
                    shareUsageData = shareUsageData,
                    onShareUsageDataChange = { shareUsageData = it },
                )
            }
        }

        PageDots(page = page, modifier = Modifier.padding(bottom = DS.Space.xl))

        Column(
            modifier = Modifier.padding(horizontal = DS.Space.xl, vertical = DS.Space.m),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(DS.Space.xs),
        ) {
            PrimaryAction(
                label = primaryLabel(onLocationPage, granted),
                onClick = {
                    when {
                        !onLocationPage -> scope.launch { pagerState.animateScrollToPage(page + 1) }
                        granted -> finish()
                        else -> requestLocation.launch(LocationPermissions)
                    }
                },
            )
            SecondaryAction(
                label = stringResource(R.string.onboarding_maybe_later),
                visible = onLocationPage && !granted,
                onClick = ::finish,
            )
        }
    }
}

@Composable
private fun primaryLabel(onLocationPage: Boolean, granted: Boolean) = stringResource(
    when {
        !onLocationPage -> R.string.onboarding_continue
        granted -> R.string.onboarding_get_started
        else -> R.string.onboarding_enable_location
    },
)

@Composable
private fun SkipBar(visible: Boolean, onSkip: () -> Unit) {
    val alpha by animateFloatAsState(if (visible) 1f else 0f, DS.Motion.fade(), label = "skip")
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = DS.Space.m, end = DS.Space.m, top = DS.Space.s),
        horizontalArrangement = Arrangement.End,
    ) {
        TextButton(onClick = onSkip, enabled = visible, modifier = Modifier.alpha(alpha)) {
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
private fun PageDots(page: Int, modifier: Modifier = Modifier) {
    val label = stringResource(R.string.onboarding_page_indicator, page + 1, PAGE_COUNT)
    Row(
        modifier = modifier.semantics { contentDescription = label },
        horizontalArrangement = Arrangement.spacedBy(DS.Space.s),
    ) {
        repeat(PAGE_COUNT) { index ->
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

/** Flat solid CTA — one fill, no gradient, no glow; only a press scale. */
@Composable
private fun PrimaryAction(label: String, onClick: () -> Unit) {
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.97f else 1f, DS.Motion.snappy(), label = "press")
    Button(
        onClick = onClick,
        interactionSource = interactions,
        shape = RoundedCornerShape(DS.Radii.card),
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
        ),
        modifier = Modifier.fillMaxWidth().height(56.dp).scale(scale),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(DS.Space.s),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text = label, style = MaterialTheme.typography.titleLarge)
            Icon(OnboardingIcons.ArrowForward, contentDescription = null, modifier = Modifier.size(20.dp))
        }
    }
}

/** Reserved slot under the CTA so the layout never jumps when it appears. */
@Composable
private fun SecondaryAction(label: String, visible: Boolean, onClick: () -> Unit) {
    val alpha by animateFloatAsState(if (visible) 1f else 0f, DS.Motion.fade(), label = "secondary")
    TextButton(
        onClick = onClick,
        enabled = visible,
        modifier = Modifier.height(40.dp).graphicsLayer { this.alpha = alpha },
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private fun Context.hasLocationPermission() = LocationPermissions.any {
    ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED
}

@PreviewLightDark
@Composable
private fun OnboardingScreenPreview() {
    BusuTheme {
        OnboardingScreen(onDone = {})
    }
}
