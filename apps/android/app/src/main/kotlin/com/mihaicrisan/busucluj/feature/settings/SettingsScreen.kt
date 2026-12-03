package com.mihaicrisan.busucluj.feature.settings

import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mihaicrisan.busucluj.BuildConfig
import com.mihaicrisan.busucluj.R
import com.mihaicrisan.busucluj.data.prefs.Appearance
import com.mihaicrisan.busucluj.data.prefs.UserSettings
import com.mihaicrisan.busucluj.data.prefs.rememberUserSettings
import com.mihaicrisan.busucluj.design.Busu
import com.mihaicrisan.busucluj.design.BusuIcon
import com.mihaicrisan.busucluj.design.BusuTheme
import com.mihaicrisan.busucluj.design.DS
import com.mihaicrisan.busucluj.design.SettingsIcons
import com.mihaicrisan.busucluj.design.openUrl
import com.mihaicrisan.busucluj.devtools.DeveloperPage
import com.mihaicrisan.busucluj.devtools.PlusDevPage
import com.mihaicrisan.busucluj.devtools.StateGalleryPage
import com.mihaicrisan.busucluj.devtools.WhatsNewDevPage
import com.mihaicrisan.busucluj.devtools.developerRow
import com.mihaicrisan.busucluj.feature.plus.PlusSettingsRow
import com.mihaicrisan.busucluj.feature.whatsnew.WhatsNewContent
import com.mihaicrisan.busucluj.feature.whatsnew.WhatsNewIcons
import com.mihaicrisan.busucluj.feature.whatsnew.WhatsNewSheet
import com.mihaicrisan.busucluj.feature.whatsnew.WhatsNewStore
import com.mihaicrisan.busucluj.notifications.NotificationAccess
import com.mihaicrisan.busucluj.notifications.askForNotifications
import com.mihaicrisan.busucluj.notifications.canPostNotifications
import com.mihaicrisan.busucluj.notifications.notificationAccess
import com.mihaicrisan.busucluj.plus.AppIcon
import com.mihaicrisan.busucluj.plus.Plus
import com.mihaicrisan.busucluj.plus.PlusAccess
import com.mihaicrisan.busucluj.telemetry.AnalyticsEvent
import com.mihaicrisan.busucluj.telemetry.Telemetry
import com.mihaicrisan.busucluj.ui.AppRequests
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private enum class SettingsPage {
    Root, Widgets, FridayReminder, AppIcon, Gift, Developer, StateGallery, WhatsNew, PlusTools;

    /** Where back goes: the developer tools return to the Developer page, every other page to the root. */
    val parent: SettingsPage?
        get() = when (this) {
            Root -> null
            StateGallery, WhatsNew, PlusTools -> Developer
            else -> Root
        }

    val depth: Int get() = parent?.let { it.depth + 1 } ?: 0
}

/**
 * The settings destination: a plain list under a collapsing large title, with
 * the Friday reminder, the widgets, the app icon and (during the gift) Busu+ on
 * their own pages. Preferences are device-local ([UserSettings]).
 */
@Composable
fun SettingsScreen(
    onClose: () -> Unit,
    onReplayOnboarding: () -> Unit,
    modifier: Modifier = Modifier,
    onNotificationToggle: (Boolean) -> Unit = {},
    settings: UserSettings = rememberUserSettings(),
    plusStatus: String? = null,
    /** Picks What's New's wording and whether the Busu+ card opens the gift page or the paywall. */
    plusAccess: PlusAccess = PlusAccess.of(null),
    onOpenPlus: () -> Unit = {},
    /** After the gift without Busu+: the lock screen switch shows off, and a tap calls [onLockScreenPlus]. */
    lockScreenNeedsPlus: Boolean = false,
    onLockScreenPlus: () -> Unit = {},
    appIcon: AppIcon = AppIcon.STANDARD,
    appIconPage: @Composable (onBack: () -> Unit) -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val appearance by settings.appearance.collectAsStateWithLifecycle(Appearance.SYSTEM)
    val vinereaVerde by settings.vinereaVerdeEnabled.collectAsStateWithLifecycle(false)
    val detailedMarkers by settings.detailedBusMarkers.collectAsStateWithLifecycle(false)
    val showBuyTickets by settings.showBuyTickets.collectAsStateWithLifecycle(true)
    val greenOnFridays by settings.greenOnFridays.collectAsStateWithLifecycle(true)
    val stationOnLockScreen by settings.stationOnLockScreen.collectAsStateWithLifecycle(true)
    val stationLinesOnMap by settings.stationLinesOnMap.collectAsStateWithLifecycle(false)
    val shareUsageData by Telemetry.enabled.collectAsStateWithLifecycle()
    var notificationsDenied by remember { mutableStateOf(false) }
    val lockScreenAccess = rememberLockScreenAccess()

    fun enable(on: Boolean) {
        scope.launch { settings.setVinereaVerdeEnabled(on) }
        onNotificationToggle(on)
        Telemetry.track(AnalyticsEvent.FridayReminderToggled(on))
    }

    val requestNotifications = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        notificationsDenied = !granted
        if (granted) enable(true)
    }

    // rechecked on every return to the app: notifications may have been turned
    // on or off in system settings meanwhile
    LifecycleResumeEffect(Unit) {
        val allowed = context.canPostNotifications()
        if (allowed) {
            notificationsDenied = false
        } else {
            scope.launch {
                if (settings.vinereaVerdeEnabled.first()) {
                    notificationsDenied = true
                    enable(false)
                }
            }
        }
        onPauseOrDispose {}
    }

    // What's New → Find a station opens Search, which Settings would cover
    val close by rememberUpdatedState(onClose)
    LaunchedEffect(Unit) { AppRequests.stationSearch.collect { close() } }

    val lockScreenOn = stationOnLockScreen && !lockScreenNeedsPlus
    SettingsContent(
        appearance = appearance,
        vinereaVerdeEnabled = vinereaVerde,
        notificationsDenied = notificationsDenied,
        detailedMarkersEnabled = detailedMarkers,
        showBuyTickets = showBuyTickets,
        stationOnLockScreen = lockScreenOn,
        lockScreenBlock = lockScreenAccess.block,
        onAllowLockScreen = { lockScreenAccess.whenAllowed {} },
        stationLinesOnMap = stationLinesOnMap,
        greenOnFridays = greenOnFridays,
        shareUsageData = shareUsageData,
        onAppearanceChange = {
            scope.launch { settings.setAppearance(it) }
            Telemetry.track(AnalyticsEvent.SettingChanged("theme", it.name.lowercase()))
        },
        onDetailedMarkersChange = {
            scope.launch { settings.setDetailedBusMarkers(it) }
            Telemetry.track(AnalyticsEvent.SettingChanged("detailed_bus_markers", it.toString()))
        },
        onShowBuyTicketsChange = {
            scope.launch { settings.setShowBuyTickets(it) }
            Telemetry.track(AnalyticsEvent.SettingChanged("show_buy_tickets", it.toString()))
        },
        onStationOnLockScreenChange = { on ->
            fun save() {
                scope.launch { settings.setStationOnLockScreen(on) }
                Telemetry.track(AnalyticsEvent.SettingChanged("station_on_lock_screen", on.toString()))
            }
            when {
                lockScreenNeedsPlus -> onLockScreenPlus()
                // turning it on while Android can still ask: the prompt first, the switch once allowed
                on && lockScreenAccess.block?.asks == true -> lockScreenAccess.whenAllowed(::save)
                else -> save()
            }
        },
        onStationLinesOnMapChange = {
            scope.launch { settings.setStationLinesOnMap(it) }
            Telemetry.track(AnalyticsEvent.SettingChanged("station_lines_on_map", it.toString()))
        },
        onGreenOnFridaysChange = {
            scope.launch { settings.setGreenOnFridays(it) }
            Telemetry.track(AnalyticsEvent.SettingChanged("green_on_fridays", it.toString()))
        },
        onShareUsageDataChange = Telemetry::changeFromSettings,
        onVinereaVerdeChange = { on ->
            val access = context.notificationAccess()
            when {
                !on -> enable(false)
                access == NotificationAccess.ALLOWED -> enable(true)
                access == NotificationAccess.ASK && !notificationsDenied ->
                    requestNotifications.askForNotifications()
                else -> notificationsDenied = true
            }
        },
        onReplayOnboarding = onReplayOnboarding,
        onClose = onClose,
        modifier = modifier,
        plusStatus = plusStatus,
        plusAccess = plusAccess,
        onOpenPlus = onOpenPlus,
        appIcon = appIcon,
        appIconPage = appIconPage,
    )
}

@Composable
private fun SettingsContent(
    appearance: Appearance,
    vinereaVerdeEnabled: Boolean,
    notificationsDenied: Boolean,
    detailedMarkersEnabled: Boolean,
    showBuyTickets: Boolean,
    stationOnLockScreen: Boolean,
    stationLinesOnMap: Boolean,
    greenOnFridays: Boolean,
    shareUsageData: Boolean,
    onAppearanceChange: (Appearance) -> Unit,
    onDetailedMarkersChange: (Boolean) -> Unit,
    onShowBuyTicketsChange: (Boolean) -> Unit,
    onStationOnLockScreenChange: (Boolean) -> Unit,
    onStationLinesOnMapChange: (Boolean) -> Unit,
    onGreenOnFridaysChange: (Boolean) -> Unit,
    onShareUsageDataChange: (Boolean) -> Unit,
    onVinereaVerdeChange: (Boolean) -> Unit,
    onReplayOnboarding: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    /** What stops the lock screen notification; null when nothing does. */
    lockScreenBlock: LockScreenBlock? = null,
    onAllowLockScreen: () -> Unit = {},
    plusStatus: String? = null,
    plusAccess: PlusAccess = PlusAccess.of(null),
    onOpenPlus: () -> Unit = {},
    appIcon: AppIcon = AppIcon.STANDARD,
    appIconPage: @Composable (onBack: () -> Unit) -> Unit = {},
) {
    var page by rememberSaveable { mutableStateOf(SettingsPage.Root) }
    BackHandler(enabled = page != SettingsPage.Root) { page = page.parent ?: SettingsPage.Root }

    // the gift ended, or See plans bought a plan: the card at the root shows the new state
    LaunchedEffect(plusAccess, page) {
        if (page == SettingsPage.Gift && plusAccess !is PlusAccess.Gift) page = SettingsPage.Root
    }

    AnimatedContent(
        targetState = page,
        modifier = modifier.background(Busu.colors.screen),
        transitionSpec = {
            val forward = targetState.depth > initialState.depth
            slideInHorizontally { if (forward) it else -it / 3 } togetherWith
                slideOutHorizontally { if (forward) -it / 3 else it }
        },
        label = "settings page",
    ) { current ->
        when (current) {
            SettingsPage.Root -> RootPage(
                appearance = appearance,
                vinereaVerdeEnabled = vinereaVerdeEnabled,
                detailedMarkersEnabled = detailedMarkersEnabled,
                showBuyTickets = showBuyTickets,
                stationOnLockScreen = stationOnLockScreen,
                lockScreenBlock = lockScreenBlock,
                onAllowLockScreen = onAllowLockScreen,
                stationLinesOnMap = stationLinesOnMap,
                greenOnFridays = greenOnFridays,
                shareUsageData = shareUsageData,
                plusStatus = plusStatus,
                plusAccess = plusAccess,
                onOpenPlus = { if (plusAccess is PlusAccess.Gift) page = SettingsPage.Gift else onOpenPlus() },
                appIcon = appIcon,
                onOpenAppIcon = { page = SettingsPage.AppIcon },
                onAppearanceChange = onAppearanceChange,
                onDetailedMarkersChange = onDetailedMarkersChange,
                onShowBuyTicketsChange = onShowBuyTicketsChange,
                onStationOnLockScreenChange = onStationOnLockScreenChange,
                onStationLinesOnMapChange = onStationLinesOnMapChange,
                onGreenOnFridaysChange = onGreenOnFridaysChange,
                onShareUsageDataChange = onShareUsageDataChange,
                onOpenWidgets = { page = SettingsPage.Widgets },
                onOpenFridayReminder = { page = SettingsPage.FridayReminder },
                onOpenDeveloper = { page = SettingsPage.Developer },
                onClose = onClose,
            )

            SettingsPage.Widgets -> WidgetSettingsPage(onBack = { page = SettingsPage.Root })

            SettingsPage.FridayReminder -> FridayReminderPage(
                enabled = vinereaVerdeEnabled,
                notificationsDenied = notificationsDenied,
                onEnabledChange = onVinereaVerdeChange,
                onBack = { page = SettingsPage.Root },
            )

            SettingsPage.AppIcon -> appIconPage { page = SettingsPage.Root }

            SettingsPage.Gift -> PlusGiftPage(
                // the gift's own end for the moment before the pop
                lastDay = Plus.giftLastDay((plusAccess as? PlusAccess.Gift)?.until ?: Plus.giftEndsAt),
                onSeePlans = onOpenPlus,
                onBack = { page = SettingsPage.Root },
            )

            SettingsPage.Developer -> DeveloperPage(
                onBack = { page = SettingsPage.Root },
                onReplayOnboarding = onReplayOnboarding,
                onOpenGallery = { page = SettingsPage.StateGallery },
                onOpenWhatsNew = { page = SettingsPage.WhatsNew },
                onOpenPlus = { page = SettingsPage.PlusTools },
                onCloseSettings = onClose,
            )

            SettingsPage.StateGallery -> StateGalleryPage(onBack = { page = SettingsPage.Developer })

            SettingsPage.WhatsNew -> WhatsNewDevPage(onBack = { page = SettingsPage.Developer })

            SettingsPage.PlusTools -> PlusDevPage(onBack = { page = SettingsPage.Developer })
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RootPage(
    appearance: Appearance,
    vinereaVerdeEnabled: Boolean,
    detailedMarkersEnabled: Boolean,
    showBuyTickets: Boolean,
    stationOnLockScreen: Boolean,
    lockScreenBlock: LockScreenBlock?,
    onAllowLockScreen: () -> Unit,
    stationLinesOnMap: Boolean,
    greenOnFridays: Boolean,
    shareUsageData: Boolean,
    plusStatus: String?,
    plusAccess: PlusAccess,
    onOpenPlus: () -> Unit,
    appIcon: AppIcon,
    onOpenAppIcon: () -> Unit,
    onAppearanceChange: (Appearance) -> Unit,
    onDetailedMarkersChange: (Boolean) -> Unit,
    onShowBuyTicketsChange: (Boolean) -> Unit,
    onStationOnLockScreenChange: (Boolean) -> Unit,
    onStationLinesOnMapChange: (Boolean) -> Unit,
    onGreenOnFridaysChange: (Boolean) -> Unit,
    onShareUsageDataChange: (Boolean) -> Unit,
    onOpenWidgets: () -> Unit,
    onOpenFridayReminder: () -> Unit,
    onOpenDeveloper: () -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val site = stringResource(R.string.settings_site_url)
    var showSupportEmail by remember { mutableStateOf(false) }
    var whatsNew by remember { mutableStateOf<WhatsNewContent?>(null) }
    val latestWhatsNew = remember { WhatsNewStore.latest }
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        modifier = Modifier.fillMaxSize().nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = Busu.colors.screen,
        topBar = {
            LargeTopAppBar(
                title = { Text(stringResource(R.string.settings_title)) },
                navigationIcon = { BackButton(onClose) },
                // the collapsed bar lifts onto the card surface once rows scroll under it
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Busu.colors.screen,
                    scrolledContainerColor = MaterialTheme.colorScheme.surface,
                ),
                scrollBehavior = scrollBehavior,
            )
        },
    ) { padding ->
        LazyColumn(contentPadding = padding) {
            if (plusStatus != null) {
                card(key = "plus", top = DS.Space.s) {
                    row { PlusSettingsRow(plusStatus, onOpenPlus, showsGift = plusAccess is PlusAccess.Gift) }
                }
            }

            section(R.string.settings_section_map_lines) {
                row {
                    SwitchRow(
                        icon = SettingsIcons.Bus,
                        title = stringResource(R.string.settings_detailed_markers),
                        subtitle = stringResource(R.string.settings_detailed_markers_subtitle),
                        checked = detailedMarkersEnabled,
                        onCheckedChange = onDetailedMarkersChange,
                    )
                }
                row {
                    SwitchRow(
                        icon = SettingsIcons.Route,
                        title = stringResource(R.string.settings_station_lines_on_map),
                        subtitle = stringResource(R.string.settings_station_lines_on_map_subtitle),
                        checked = stationLinesOnMap,
                        onCheckedChange = onStationLinesOnMapChange,
                    )
                }
                row {
                    SwitchRow(
                        icon = SettingsIcons.Ticket,
                        title = stringResource(R.string.settings_buy_tickets),
                        subtitle = stringResource(R.string.settings_buy_tickets_subtitle),
                        checked = showBuyTickets,
                        onCheckedChange = onShowBuyTicketsChange,
                    )
                }
            }

            section(R.string.settings_section_outside) {
                row {
                    SettingsRow(
                        icon = SettingsIcons.WidgetGrid,
                        title = stringResource(R.string.settings_section_widgets),
                        trailing = SettingsIcons.ChevronRight,
                        onClick = onOpenWidgets,
                    )
                }
                row { LockScreenRow(stationOnLockScreen, onStationOnLockScreenChange, lockScreenBlock, onAllowLockScreen) }
                row {
                    SettingsRow(
                        icon = SettingsIcons.Leaf,
                        title = stringResource(R.string.settings_vinerea_verde),
                        value = stringResource(if (vinereaVerdeEnabled) R.string.settings_friday_at else R.string.settings_friday_off),
                        trailing = SettingsIcons.ChevronRight,
                        onClick = onOpenFridayReminder,
                    )
                }
            }

            section(R.string.settings_section_appearance) {
                row { ThemeRow(selected = appearance, onSelect = onAppearanceChange) }
                row {
                    SettingsRow(
                        icon = SettingsIcons.AppIcon,
                        title = stringResource(R.string.settings_app_icon),
                        value = stringResource(appIcon.nameRes),
                        trailing = SettingsIcons.ChevronRight,
                        onClick = onOpenAppIcon,
                    )
                }
                row {
                    SwitchRow(
                        icon = SettingsIcons.Palette,
                        title = stringResource(R.string.settings_green_on_fridays),
                        subtitle = stringResource(R.string.settings_green_on_fridays_subtitle),
                        checked = greenOnFridays,
                        onCheckedChange = onGreenOnFridaysChange,
                    )
                }
                row { LanguageRow() }
            }

            section(R.string.settings_section_privacy) {
                row {
                    SwitchRow(
                        icon = SettingsIcons.Chart,
                        title = stringResource(R.string.settings_usage_data),
                        subtitle = stringResource(R.string.settings_usage_data_subtitle),
                        checked = shareUsageData,
                        onCheckedChange = onShareUsageDataChange,
                    )
                }
                row {
                    SettingsRow(
                        icon = SettingsIcons.Shield,
                        title = stringResource(R.string.settings_privacy),
                        trailing = SettingsIcons.OpenInNew,
                        onClick = { context.openUrl("$site/privacy") },
                    )
                }
            }

            section(R.string.settings_section_help) {
                row {
                    SettingsRow(
                        icon = SettingsIcons.Help,
                        title = stringResource(R.string.settings_help),
                        trailing = SettingsIcons.OpenInNew,
                        onClick = { context.openUrl("$site/help") },
                    )
                }
                row {
                    SettingsRow(
                        icon = SettingsIcons.Feedback,
                        title = stringResource(R.string.settings_send_feedback),
                        trailing = SettingsIcons.OpenInNew,
                        onClick = {
                            Telemetry.track(AnalyticsEvent.FeedbackTapped)
                            if (!context.sendFeedback()) showSupportEmail = true
                        },
                    )
                }
            }

            section(
                titleRes = R.string.settings_section_about,
                footer = {
                    Column(verticalArrangement = Arrangement.spacedBy(DS.Space.xs)) {
                        Footnote(stringResource(R.string.settings_footer_source))
                        Footnote(stringResource(R.string.settings_footer_copyright))
                    }
                },
            ) {
                row {
                    SettingsRow(
                        icon = SettingsIcons.Info,
                        title = stringResource(R.string.settings_version),
                        value = appVersion(),
                    )
                }
                if (latestWhatsNew != null) {
                    row {
                        SettingsRow(
                            icon = WhatsNewIcons.forId("new"),
                            title = stringResource(R.string.whats_new),
                            trailing = SettingsIcons.ChevronRight,
                            onClick = {
                                whatsNew = WhatsNewStore.pending ?: latestWhatsNew
                                WhatsNewStore.markSeen()
                            },
                        )
                    }
                }
                row {
                    SettingsRow(
                        icon = SettingsIcons.Document,
                        title = stringResource(R.string.settings_terms),
                        trailing = SettingsIcons.OpenInNew,
                        onClick = { context.openUrl("$site/terms") },
                    )
                }
            }

            developerRow(onOpen = onOpenDeveloper)

            // one quiet line and the app icon to sign off the page
            item(key = "signature") {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(vertical = DS.Space.l),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(DS.Space.m),
                ) {
                    Footnote(stringResource(R.string.settings_signature))
                    BusuIcon(size = 32.dp, cornerRadius = 7.dp)
                }
            }
        }
    }

    if (showSupportEmail) {
        SupportEmailDialog(onDismiss = { showSupportEmail = false })
    }
    whatsNew?.let { WhatsNewSheet(it, plusAccess, onDismiss = { whatsNew = null }) }
}

/** No mail app took the `mailto:` intent — offer the address to copy instead. */
@Composable
private fun SupportEmailDialog(onDismiss: () -> Unit) {
    val clipboard = LocalClipboardManager.current
    val email = stringResource(R.string.settings_feedback_email)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_send_feedback)) },
        text = { Text(email) },
        confirmButton = {
            TextButton(onClick = {
                clipboard.setText(AnnotatedString(email))
                onDismiss()
            }) { Text(stringResource(R.string.settings_copy_email)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.settings_done)) }
        },
    )
}

@Composable
private fun Footnote(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        modifier = modifier,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

private fun appVersion() = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"

/** False when no mail app takes the `mailto:` intent. */
private fun Context.sendFeedback(): Boolean {
    val intent = Intent(Intent.ACTION_SENDTO, "mailto:${getString(R.string.settings_feedback_email)}".toUri())
        .putExtra(Intent.EXTRA_SUBJECT, getString(R.string.settings_feedback_email_subject))
        .putExtra(Intent.EXTRA_TEXT, getString(R.string.settings_feedback_email_body, appVersion()))
    return runCatching { startActivity(intent) }.isSuccess
}

@PreviewLightDark
@Composable
private fun SettingsScreenPreview() {
    BusuTheme {
        var appearance by remember { mutableStateOf(Appearance.SYSTEM) }
        var reminder by remember { mutableStateOf(true) }
        var detailed by remember { mutableStateOf(false) }
        var tickets by remember { mutableStateOf(true) }
        var stationLockScreen by remember { mutableStateOf(true) }
        var stationLines by remember { mutableStateOf(false) }
        var green by remember { mutableStateOf(true) }
        var usage by remember { mutableStateOf(true) }
        SettingsContent(
            appearance = appearance,
            vinereaVerdeEnabled = reminder,
            notificationsDenied = false,
            detailedMarkersEnabled = detailed,
            showBuyTickets = tickets,
            stationOnLockScreen = stationLockScreen,
            stationLinesOnMap = stationLines,
            greenOnFridays = green,
            shareUsageData = usage,
            onAppearanceChange = { appearance = it },
            onDetailedMarkersChange = { detailed = it },
            onShowBuyTicketsChange = { tickets = it },
            onStationOnLockScreenChange = { stationLockScreen = it },
            onStationLinesOnMapChange = { stationLines = it },
            onGreenOnFridaysChange = { green = it },
            onShareUsageDataChange = { usage = it },
            onVinereaVerdeChange = { reminder = it },
            onReplayOnboarding = {},
            onClose = {},
        )
    }
}
