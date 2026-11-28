package com.mihaicrisan.busucluj.feature.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mihaicrisan.busucluj.BuildConfig
import com.mihaicrisan.busucluj.R
import com.mihaicrisan.busucluj.notifications.NotificationAccess
import com.mihaicrisan.busucluj.notifications.askForNotifications
import com.mihaicrisan.busucluj.notifications.canPostNotifications
import com.mihaicrisan.busucluj.notifications.notificationAccess
import com.mihaicrisan.busucluj.notifications.openNotificationSettings
import com.mihaicrisan.busucluj.data.prefs.Appearance
import com.mihaicrisan.busucluj.data.prefs.UserSettings
import com.mihaicrisan.busucluj.data.prefs.rememberUserSettings
import com.mihaicrisan.busucluj.design.Busu
import com.mihaicrisan.busucluj.design.BusuIcon
import com.mihaicrisan.busucluj.design.BusuTheme
import com.mihaicrisan.busucluj.design.DS
import com.mihaicrisan.busucluj.design.SettingsIcons
import com.mihaicrisan.busucluj.design.openUrl
import com.mihaicrisan.busucluj.devtools.PlusDevPage
import com.mihaicrisan.busucluj.devtools.StateGalleryPage
import com.mihaicrisan.busucluj.devtools.WhatsNewDevPage
import com.mihaicrisan.busucluj.devtools.developerSection
import com.mihaicrisan.busucluj.feature.plus.PlusSettingsRow
import com.mihaicrisan.busucluj.feature.plus.PlusTag
import com.mihaicrisan.busucluj.feature.whatsnew.WhatsNewContent
import com.mihaicrisan.busucluj.plus.AppIcon
import com.mihaicrisan.busucluj.plus.PlusAccess
import com.mihaicrisan.busucluj.feature.whatsnew.WhatsNewIcons
import com.mihaicrisan.busucluj.feature.whatsnew.WhatsNewSheet
import com.mihaicrisan.busucluj.feature.whatsnew.WhatsNewStore
import com.mihaicrisan.busucluj.telemetry.AnalyticsEvent
import com.mihaicrisan.busucluj.telemetry.Telemetry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private enum class SettingsPage { Root, Widgets, VinereaVerde, AppIcon, StateGallery, WhatsNew, PlusTools }

/**
 * The settings destination — a plain list under a collapsing large title, with
 * the Vinerea Verde reminder on its own sub-page. Preferences are device-local
 * ([UserSettings]); enabling the reminder asks for notifications first. When
 * notifications are refused or later turned off in system settings, the
 * reminder flips off and the sub-page says where to turn them back on.
 */
@Composable
fun SettingsScreen(
    onClose: () -> Unit,
    onReplayOnboarding: () -> Unit,
    modifier: Modifier = Modifier,
    onNotificationToggle: (Boolean) -> Unit = {},
    settings: UserSettings = rememberUserSettings(),
    plusStatus: String? = null,
    /** Picks What's New's wording: the gift's, or the one after it. */
    plusAccess: PlusAccess = PlusAccess.of(null),
    onOpenPlus: () -> Unit = {},
    /** After the gift without Busu+: the lock screen switch shows off with a Busu+ tag, and a tap calls [onLockScreenPlus]. */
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

    SettingsContent(
        appearance = appearance,
        vinereaVerdeEnabled = vinereaVerde,
        notificationsDenied = notificationsDenied,
        detailedMarkersEnabled = detailedMarkers,
        showBuyTickets = showBuyTickets,
        stationOnLockScreen = stationOnLockScreen && !lockScreenNeedsPlus,
        lockScreenNeedsPlus = lockScreenNeedsPlus,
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
        onStationOnLockScreenChange = {
            if (lockScreenNeedsPlus) {
                onLockScreenPlus()
            } else {
                scope.launch { settings.setStationOnLockScreen(it) }
                Telemetry.track(AnalyticsEvent.SettingChanged("station_on_lock_screen", it.toString()))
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
    lockScreenNeedsPlus: Boolean = false,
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
    plusStatus: String? = null,
    plusAccess: PlusAccess = PlusAccess.of(null),
    onOpenPlus: () -> Unit = {},
    appIcon: AppIcon = AppIcon.STANDARD,
    appIconPage: @Composable (onBack: () -> Unit) -> Unit = {},
) {
    var page by rememberSaveable { mutableStateOf(SettingsPage.Root) }
    BackHandler(enabled = page != SettingsPage.Root) { page = SettingsPage.Root }

    AnimatedContent(
        targetState = page,
        modifier = modifier.background(Busu.colors.screen),
        transitionSpec = {
            val forward = targetState != SettingsPage.Root
            slideInHorizontally { if (forward) it else -it / 3 } togetherWith
                slideOutHorizontally { if (forward) -it / 3 else it }
        },
        label = "settings page",
    ) { current ->
        when (current) {
            SettingsPage.Root -> RootPage(
                appearance = appearance,
                detailedMarkersEnabled = detailedMarkersEnabled,
                showBuyTickets = showBuyTickets,
                stationOnLockScreen = stationOnLockScreen,
                lockScreenNeedsPlus = lockScreenNeedsPlus,
                stationLinesOnMap = stationLinesOnMap,
                shareUsageData = shareUsageData,
                plusStatus = plusStatus,
                plusAccess = plusAccess,
                onOpenPlus = onOpenPlus,
                appIcon = appIcon,
                onOpenAppIcon = { page = SettingsPage.AppIcon },
                onAppearanceChange = onAppearanceChange,
                onDetailedMarkersChange = onDetailedMarkersChange,
                onShowBuyTicketsChange = onShowBuyTicketsChange,
                onStationOnLockScreenChange = onStationOnLockScreenChange,
                onStationLinesOnMapChange = onStationLinesOnMapChange,
                onShareUsageDataChange = onShareUsageDataChange,
                onOpenWidgets = { page = SettingsPage.Widgets },
                onOpenVinereaVerde = { page = SettingsPage.VinereaVerde },
                onOpenStateGallery = { page = SettingsPage.StateGallery },
                onOpenWhatsNewTools = { page = SettingsPage.WhatsNew },
                onOpenPlusTools = { page = SettingsPage.PlusTools },
                onReplayOnboarding = onReplayOnboarding,
                onClose = onClose,
            )

            SettingsPage.Widgets -> WidgetSettingsPage(onBack = { page = SettingsPage.Root })

            SettingsPage.VinereaVerde -> VinereaVerdePage(
                greenOnFridays = greenOnFridays,
                onGreenOnFridaysChange = onGreenOnFridaysChange,
                enabled = vinereaVerdeEnabled,
                notificationsDenied = notificationsDenied,
                onEnabledChange = onVinereaVerdeChange,
                onBack = { page = SettingsPage.Root },
            )

            SettingsPage.AppIcon -> appIconPage { page = SettingsPage.Root }

            SettingsPage.StateGallery -> StateGalleryPage(onBack = { page = SettingsPage.Root })

            SettingsPage.WhatsNew -> WhatsNewDevPage(onBack = { page = SettingsPage.Root })

            SettingsPage.PlusTools -> PlusDevPage(onBack = { page = SettingsPage.Root })
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RootPage(
    appearance: Appearance,
    detailedMarkersEnabled: Boolean,
    showBuyTickets: Boolean,
    stationOnLockScreen: Boolean,
    lockScreenNeedsPlus: Boolean,
    stationLinesOnMap: Boolean,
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
    onShareUsageDataChange: (Boolean) -> Unit,
    onOpenWidgets: () -> Unit,
    onOpenVinereaVerde: () -> Unit,
    onOpenStateGallery: () -> Unit,
    onOpenWhatsNewTools: () -> Unit,
    onOpenPlusTools: () -> Unit,
    onReplayOnboarding: () -> Unit,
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
                item(key = "plus") { PlusSettingsRow(plusStatus, onOpenPlus, Modifier.padding(top = DS.Space.s)) }
            }

            section(R.string.settings_section_map) {
                row {
                    SwitchRow(
                        icon = SettingsIcons.Bus,
                        title = stringResource(R.string.settings_detailed_markers),
                        subtitle = stringResource(R.string.settings_detailed_markers_subtitle),
                        checked = detailedMarkersEnabled,
                        onCheckedChange = onDetailedMarkersChange,
                    )
                }
            }

            section(R.string.settings_section_line_page) {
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

            section(R.string.settings_section_station_page) {
                row {
                    SwitchRow(
                        icon = ImageVector.vectorResource(R.drawable.ic_sheet_bell_active),
                        title = stringResource(R.string.settings_station_on_lock_screen),
                        subtitle = stringResource(R.string.settings_station_on_lock_screen_subtitle),
                        checked = stationOnLockScreen,
                        onCheckedChange = onStationOnLockScreenChange,
                        titleTag = if (lockScreenNeedsPlus) {
                            { PlusTag() }
                        } else {
                            null
                        },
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
            }

            section(R.string.settings_section_widgets) {
                row {
                    SettingsRow(
                        icon = SettingsIcons.Widgets,
                        title = stringResource(R.string.settings_widgets_row),
                        trailing = SettingsIcons.ChevronRight,
                        onClick = onOpenWidgets,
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
                        onClick = onOpenAppIcon,
                    )
                }
                row { LanguageRow() }
            }

            section(R.string.settings_section_notifications) {
                row {
                    SettingsRow(
                        icon = SettingsIcons.Leaf,
                        title = stringResource(R.string.settings_vinerea_verde_row),
                        trailing = SettingsIcons.ChevronRight,
                        onClick = onOpenVinereaVerde,
                    )
                }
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
            }

            section(R.string.settings_section_support) {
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
                        icon = SettingsIcons.Shield,
                        title = stringResource(R.string.settings_privacy),
                        trailing = SettingsIcons.OpenInNew,
                        onClick = { context.openUrl("$site/privacy") },
                    )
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

            if (BuildConfig.DEBUG) {
                section(R.string.settings_section_debug) {
                    row {
                        SettingsRow(
                            icon = SettingsIcons.Cloud,
                            title = stringResource(R.string.settings_debug_backend),
                            value = Uri.parse(BuildConfig.CONVEX_URL).host.orEmpty(),
                        )
                    }
                    row {
                        SettingsRow(
                            icon = SettingsIcons.Replay,
                            title = stringResource(R.string.settings_debug_replay_onboarding),
                            onClick = onReplayOnboarding,
                        )
                    }
                    row {
                        SettingsRow(
                            icon = SettingsIcons.LocationOff,
                            title = stringResource(R.string.settings_debug_location_permission),
                            trailing = SettingsIcons.OpenInNew,
                            onClick = { context.openAppSettings() },
                        )
                    }
                }
            }

            developerSection(
                onOpenGallery = onOpenStateGallery,
                onOpenWhatsNew = onOpenWhatsNewTools,
                onOpenPlus = onOpenPlusTools,
                onClose = onClose,
            )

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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VinereaVerdePage(
    greenOnFridays: Boolean,
    onGreenOnFridaysChange: (Boolean) -> Unit,
    enabled: Boolean,
    notificationsDenied: Boolean,
    onEnabledChange: (Boolean) -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    Scaffold(
        containerColor = Busu.colors.screen,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_vinerea_verde_row)) },
                navigationIcon = { BackButton(onBack) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Busu.colors.screen),
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .verticalScroll(rememberScrollState()),
        ) {
            Column(
                modifier = Modifier.padding(horizontal = DS.Space.l, vertical = DS.Space.s),
                verticalArrangement = Arrangement.spacedBy(DS.Space.m),
            ) {
                Text(
                    text = stringResource(R.string.settings_vinerea_verde_headline),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = stringResource(R.string.settings_vinerea_verde_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Box(Modifier.padding(horizontal = DS.Space.l, vertical = DS.Space.s)) {
                SettingsSegment(segmentShape(0, 0)) {
                    SwitchRow(
                        icon = SettingsIcons.Contrast,
                        title = stringResource(R.string.settings_green_on_fridays),
                        subtitle = stringResource(R.string.settings_green_on_fridays_subtitle),
                        checked = greenOnFridays,
                        onCheckedChange = onGreenOnFridaysChange,
                    )
                }
            }
            Box(Modifier.padding(horizontal = DS.Space.l, vertical = DS.Space.s)) {
                SettingsSegment(segmentShape(0, 0)) {
                    SwitchRow(
                        icon = SettingsIcons.Leaf,
                        title = stringResource(R.string.settings_vinerea_verde),
                        subtitle = stringResource(R.string.settings_vinerea_verde_footer),
                        checked = enabled,
                        onCheckedChange = onEnabledChange,
                    )
                }
            }
            AnimatedVisibility(visible = notificationsDenied) {
                NotificationsDeniedNote(onOpenSettings = { context.openNotificationSettings() })
            }
        }
    }
}

@Composable
private fun NotificationsDeniedNote(onOpenSettings: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = DS.Space.l, vertical = DS.Space.s)
            .background(Busu.colors.cardInterior, segmentShape(0, 0))
            .padding(start = DS.Space.card, end = DS.Space.card, top = DS.Space.card, bottom = DS.Space.xs),
    ) {
        Text(
            text = stringResource(R.string.settings_notifications_denied),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        TextButton(onClick = onOpenSettings, modifier = Modifier.align(Alignment.End)) {
            Text(stringResource(R.string.settings_open_settings))
        }
    }
}

@Composable
internal fun BackButton(onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(imageVector = SettingsIcons.ArrowBack, contentDescription = stringResource(R.string.settings_back))
    }
}

/** The rows of one settings section, collected so each knows its place in the group. */
internal class SettingsGroup {
    val rows = mutableListOf<@Composable () -> Unit>()

    fun row(content: @Composable () -> Unit) {
        rows += content
    }
}

/**
 * A Material 3 Expressive settings section, as in Android 16's Settings: a
 * primary-coloured caption over the section's rows, each on its own segment of
 * one rounded group — large outer corners, small inner ones, a 2dp gap where
 * iOS would draw a hairline. An optional [footer] reads under the group.
 */
internal fun LazyListScope.section(
    titleRes: Int,
    footer: (@Composable () -> Unit)? = null,
    rows: SettingsGroup.() -> Unit,
) {
    val group = SettingsGroup().apply(rows)
    item(key = titleRes) {
        Column(Modifier.padding(horizontal = DS.Space.l)) {
            Text(
                text = stringResource(titleRes),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(start = DS.Space.l, top = DS.Space.xl, bottom = DS.Space.s),
            )
            Column(verticalArrangement = Arrangement.spacedBy(SegmentGap)) {
                group.rows.forEachIndexed { index, row ->
                    SettingsSegment(segmentShape(index, group.rows.lastIndex)) { row() }
                }
            }
            if (footer != null) {
                Box(Modifier.padding(start = DS.Space.l, end = DS.Space.l, top = DS.Space.s)) { footer() }
            }
        }
    }
}

@Composable
internal fun SettingsSegment(shape: Shape, content: @Composable () -> Unit) {
    Box(Modifier.fillMaxWidth().clip(shape).background(Busu.colors.cardInterior)) { content() }
}

/** Outer corners round the whole group; the joins between rows stay tight. */
internal fun segmentShape(index: Int, lastIndex: Int) = RoundedCornerShape(
    topStart = if (index == 0) SegmentOuterRadius else SegmentInnerRadius,
    topEnd = if (index == 0) SegmentOuterRadius else SegmentInnerRadius,
    bottomStart = if (index == lastIndex) SegmentOuterRadius else SegmentInnerRadius,
    bottomEnd = if (index == lastIndex) SegmentOuterRadius else SegmentInnerRadius,
)

private val SegmentOuterRadius = 20.dp
private val SegmentInnerRadius = 4.dp
private val SegmentGap = 2.dp

/**
 * One plain row: monochrome icon, title, and either a trailing [value], a
 * [trailing] glyph, or a custom [trailingContent].
 */
@Composable
internal fun SettingsRow(
    icon: ImageVector,
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    value: String? = null,
    trailing: ImageVector? = null,
    onClick: (() -> Unit)? = null,
    trailingContent: (@Composable () -> Unit)? = null,
    /** Beside the title, like the Busu+ tag on something that needs it. */
    titleTag: (@Composable () -> Unit)? = null,
) {
    ListItem(
        headlineContent = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DS.Space.s)) {
                Text(title, modifier = Modifier.weight(1f, fill = false))
                titleTag?.invoke()
            }
        },
        modifier = modifier.then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        supportingContent = subtitle?.let { { Text(it) } },
        leadingContent = { Icon(icon, contentDescription = null, modifier = Modifier.size(24.dp)) },
        trailingContent = trailingContent ?: when {
            value != null -> {
                { Text(value, style = MaterialTheme.typography.bodyMedium) }
            }

            trailing != null -> {
                { Icon(trailing, contentDescription = null, modifier = Modifier.size(20.dp)) }
            }

            else -> null
        },
        colors = ListItemDefaults.colors(
            containerColor = Color.Transparent,
            leadingIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
            trailingIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
        ),
    )
}

@Composable
internal fun SwitchRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    titleTag: (@Composable () -> Unit)? = null,
) {
    SettingsRow(
        icon = icon,
        title = title,
        modifier = modifier,
        subtitle = subtitle,
        onClick = { onCheckedChange(!checked) },
        trailingContent = { Switch(checked = checked, onCheckedChange = onCheckedChange) },
        titleTag = titleTag,
    )
}

/** "Theme" with the current value trailing; the menu drops from that value. */
@Composable
private fun ThemeRow(selected: Appearance, onSelect: (Appearance) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    SettingsRow(
        icon = SettingsIcons.Contrast,
        title = stringResource(R.string.settings_theme),
        onClick = { expanded = true },
        trailingContent = {
            Box {
                Text(stringResource(selected.labelRes), style = MaterialTheme.typography.bodyMedium)
                DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                    Appearance.entries.forEach { option ->
                        DropdownMenuItem(
                            text = { Text(stringResource(option.labelRes)) },
                            onClick = {
                                expanded = false
                                onSelect(option)
                            },
                            trailingIcon = if (option == selected) {
                                { Icon(SettingsIcons.Check, contentDescription = null) }
                            } else {
                                null
                            },
                        )
                    }
                }
            }
        },
    )
}

private val Appearance.labelRes: Int
    get() = when (this) {
        Appearance.SYSTEM -> R.string.settings_appearance_system
        Appearance.LIGHT -> R.string.settings_appearance_light
        Appearance.DARK -> R.string.settings_appearance_dark
    }

/**
 * The per-app language, kept by AppCompat (the system on 13+, its own store
 * below). Choosing one recreates the activity in that language.
 */
@Composable
private fun LanguageRow() {
    var expanded by remember { mutableStateOf(false) }
    val selected = remember { AppLanguage.current() }
    SettingsRow(
        icon = SettingsIcons.Language,
        title = stringResource(R.string.settings_language),
        onClick = { expanded = true },
        trailingContent = {
            Box {
                Text(selected.label(), style = MaterialTheme.typography.bodyMedium)
                DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                    AppLanguage.entries.forEach { option ->
                        DropdownMenuItem(
                            text = { Text(option.label()) },
                            onClick = {
                                expanded = false
                                if (option != selected) {
                                    Telemetry.track(AnalyticsEvent.SettingChanged("language", option.name.lowercase()))
                                    AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(option.tag))
                                }
                            },
                            trailingIcon = if (option == selected) {
                                { Icon(SettingsIcons.Check, contentDescription = null) }
                            } else {
                                null
                            },
                        )
                    }
                }
            }
        },
    )
}

/** Each language is named in itself; [tag] is empty for "follow the system". */
private enum class AppLanguage(val tag: String) {
    SYSTEM(""),
    RO("ro"),
    EN("en"),
    ;

    @Composable
    fun label() = when (this) {
        SYSTEM -> stringResource(R.string.settings_language_system)
        RO -> "Română"
        EN -> "English"
    }

    companion object {
        fun current(): AppLanguage {
            val language = AppCompatDelegate.getApplicationLocales()[0]?.language
            return entries.firstOrNull { it.tag.isNotEmpty() && it.tag == language } ?: SYSTEM
        }
    }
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
    val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:${getString(R.string.settings_feedback_email)}"))
        .putExtra(Intent.EXTRA_SUBJECT, getString(R.string.settings_feedback_email_subject))
        .putExtra(Intent.EXTRA_TEXT, getString(R.string.settings_feedback_email_body, appVersion()))
    return runCatching { startActivity(intent) }.isSuccess
}

private fun Context.openAppSettings() {
    runCatching {
        startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
    }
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
