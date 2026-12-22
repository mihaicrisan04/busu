package com.mihaicrisan.busucluj.ui

import android.graphics.Color
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.mihaicrisan.busucluj.AppGraph
import com.mihaicrisan.busucluj.StationToOpen
import com.mihaicrisan.busucluj.data.prefs.Appearance
import com.mihaicrisan.busucluj.data.prefs.rememberUserSettings
import com.mihaicrisan.busucluj.design.BrandTone
import com.mihaicrisan.busucluj.design.BusuTheme
import com.mihaicrisan.busucluj.devtools.DebugOverrides
import com.mihaicrisan.busucluj.feature.onboarding.OnboardingScreen
import com.mihaicrisan.busucluj.feature.plus.PlusPaywall
import com.mihaicrisan.busucluj.feature.plus.plusStatus
import com.mihaicrisan.busucluj.feature.plus.rememberPlusOffers
import com.mihaicrisan.busucluj.feature.settings.AppIconPage
import com.mihaicrisan.busucluj.feature.settings.SettingsScreen
import com.mihaicrisan.busucluj.feature.status.AppGateView
import com.mihaicrisan.busucluj.feature.tips.TipStore
import com.mihaicrisan.busucluj.feature.whatsnew.WhatsNewStore
import com.mihaicrisan.busucluj.notifications.FridayTrigger
import com.mihaicrisan.busucluj.notifications.NotificationService
import com.mihaicrisan.busucluj.plus.AppIcon
import com.mihaicrisan.busucluj.live.LiveLock
import com.mihaicrisan.busucluj.live.LocalLiveLock
import com.mihaicrisan.busucluj.plus.PaywallTrigger
import com.mihaicrisan.busucluj.plus.PlusLink
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.Instant

@Composable
fun BusuApp(graph: AppGraph, stationToOpen: StationToOpen? = null, onStationOpened: () -> Unit = {}) {
    val settings = rememberUserSettings()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    val appearance by settings.appearance.collectAsStateWithLifecycle(Appearance.SYSTEM)
    // null until DataStore answers, so returning users never flash the onboarding
    val onboarded by remember(settings) {
        settings.onboarded.flow.map<Boolean, Boolean?> { it }
    }.collectAsStateWithLifecycle(null)

    // a fresh install starts with this version seen; someone onboarded before What's New catches up
    LaunchedEffect(onboarded) { onboarded?.let(WhatsNewStore::bootstrap) }
    LaunchedEffect(onboarded) { TipStore.setOnboarded(onboarded == true) }

    var showSettings by remember { mutableStateOf(false) }
    // a station link opens on the map, so Settings gets out of its way
    LaunchedEffect(stationToOpen) { if (stationToOpen != null) showSettings = false }
    val paywall by graph.paywall.model.collectAsStateWithLifecycle()
    // the last paywall stays drawn while it slides away
    var lastPaywall by remember { mutableStateOf(paywall) }
    if (paywall != null) lastPaywall = paywall
    val appIcon by graph.appIcons.current.collectAsStateWithLifecycle()
    // unlocked until the saved purchase loads, so a buyer never sees the Busu+ tags flash
    val entitled by remember(graph) { graph.plus.entitled }.collectAsStateWithLifecycle(true)
    val plusAccess by graph.plus.access.collectAsStateWithLifecycle()
    val liveLock = remember(entitled) { LiveLock(isLocked = !entitled, openPaywall = { graph.paywall.open(PlusLink.live(it)) }) }
    val gate by graph.appGate.screen.collectAsStateWithLifecycle()
    val gateChecking by graph.appGate.isChecking.collectAsStateWithLifecycle()
    // the last screen stays drawn while the gate fades out
    var lastGate by remember { mutableStateOf(gate) }
    if (gate != null) lastGate = gate

    val darkTheme = appearance.isDark(isSystemInDarkTheme())
    // system bar icons follow the resolved theme, in-app override included —
    // not just the device setting enableEdgeToEdge() reads on its own
    val activity = LocalActivity.current as? ComponentActivity
    // not a LaunchedEffect: it would land after a screen below set its own icons
    DisposableEffect(activity, darkTheme) {
        val style = if (darkTheme) {
            SystemBarStyle.dark(Color.TRANSPARENT)
        } else {
            SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        }
        activity?.enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
        onDispose {}
    }

    val greenOnFridays by settings.greenOnFridays.collectAsState()
    BusuTheme(darkTheme = darkTheme, tone = rememberBrandTone(greenOnFridays)) {
        Box(Modifier.fillMaxSize().hiddenFromTalkBack(gate != null)) {
            // the app under a paywall is out of TalkBack's reach, so it lands on the paywall
            Box(Modifier.fillMaxSize().hiddenFromTalkBack(paywall != null)) {
                // onboarding covers the app, so TalkBack starts on onboarding
                Box(Modifier.fillMaxSize().hiddenFromTalkBack(onboarded == false)) {
                    CompositionLocalProvider(LocalLiveLock provides liveLock) {
                        AppTabHost(
                            graph = graph,
                            onOpenSettings = { showSettings = true },
                            stationToOpen = stationToOpen,
                            onStationOpened = onStationOpened,
                            isCovered = showSettings || onboarded != true || gate != null || paywall != null,
                        )
                    }

                    // settings is a pushed full-screen destination, not a sheet — back pops it
                    AnimatedVisibility(
                        visible = showSettings,
                        enter = slideInHorizontally { it / 4 } + fadeIn(),
                        exit = slideOutHorizontally { it / 4 } + fadeOut(),
                    ) {
                        BackHandler { showSettings = false }
                        SettingsScreen(
                            onClose = { showSettings = false },
                            // settings slides away first, then onboarding fades in over the app
                            onReplayOnboarding = {
                                showSettings = false
                                scope.launch {
                                    delay(REPLAY_ONBOARDING_DELAY_MS)
                                    settings.onboarded.set(false)
                                }
                            },
                            onNotificationToggle = { enabled -> NotificationService.sync(context, enabled) },
                            settings = settings,
                            modifier = Modifier.fillMaxSize(),
                            plusStatus = if (graph.paywall.isAvailable) plusStatus(plusAccess, rememberPlusOffers(graph.plus)) else null,
                            plusAccess = plusAccess,
                            onOpenPlus = { graph.paywall.present(PaywallTrigger.SETTINGS) },
                            lockScreenNeedsPlus = liveLock.isLocked,
                            onLockScreenPlus = { graph.paywall.open(PlusLink.STATION_WATCH) },
                            appIcon = appIcon,
                            appIconPage = { onBack -> AppIconPage(graph.appIcons, graph.plus, graph.paywall, onBack) },
                        )
                    }
                }

                AnimatedVisibility(visible = onboarded == false, enter = fadeIn(tween(500)), exit = fadeOut(tween(350))) {
                    OnboardingScreen(
                        onDone = { scope.launch { settings.onboarded.set(true) } },
                        modifier = Modifier.swallowTouches(),
                    )
                }
            }

            // Busu+ rises over whatever is showing, Settings included
            AnimatedVisibility(
                visible = paywall != null,
                enter = slideInVertically { it } + fadeIn(),
                exit = slideOutVertically { it } + fadeOut(),
            ) {
                lastPaywall?.let { model ->
                    PlusPaywall(
                        access = plusAccess,
                        offers = rememberPlusOffers(graph.plus),
                        model = model,
                        onClose = graph.paywall::dismiss,
                        onUseGoldIcon = { graph.appIcons.select(AppIcon.GOLD) },
                        modifier = Modifier.fillMaxSize().swallowTouches(),
                    )
                }
            }
        }

        // the app gate covers everything, onboarding included: back leaves the
        // app and no touch reaches what's under it
        AnimatedVisibility(visible = gate != null, enter = fadeIn(tween(350)), exit = fadeOut(tween(350))) {
            BackHandler { activity?.finish() }
            lastGate?.let { screen ->
                AppGateView(
                    screen = screen,
                    onRetry = graph.appGate::check,
                    isChecking = gateChecking,
                    modifier = Modifier.swallowTouches(),
                )
            }
        }
    }
}

/**
 * Today's tone in Cluj, flipping at midnight while the app is in front. Settings →
 * Developer can stand in for the day; the Friday green switch in Settings still applies.
 */
@Composable
private fun rememberBrandTone(greenOnFridays: Boolean): BrandTone {
    val override by DebugOverrides.state.collectAsStateWithLifecycle()
    var today by remember { mutableStateOf(BrandTone.on(Instant.now())) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                val now = Instant.now()
                today = BrandTone.on(now)
                delay(Duration.between(now, FridayTrigger.nextDayStart(now)).toMillis())
            }
        }
    }
    return BrandTone.resolve(forced = override.brandTone, greenOnFridays = greenOnFridays, today = today)
}

/** Covered by a full-screen layer, so TalkBack skips it. */
private fun Modifier.hiddenFromTalkBack(hidden: Boolean) = if (hidden) clearAndSetSemantics {} else this

/**
 * Takes every touch on this layer, so none falls through to the screen under it.
 * Consumes nothing: a consumed move cancels the taps and drags of the children.
 */
private fun Modifier.swallowTouches() = pointerInput(Unit) {}

private const val REPLAY_ONBOARDING_DELAY_MS = 400L
