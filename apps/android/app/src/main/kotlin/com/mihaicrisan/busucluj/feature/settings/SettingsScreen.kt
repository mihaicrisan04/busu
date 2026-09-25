package com.mihaicrisan.busucluj.feature.settings

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mihaicrisan.busucluj.BuildConfig
import com.mihaicrisan.busucluj.R
import com.mihaicrisan.busucluj.data.prefs.Appearance
import com.mihaicrisan.busucluj.data.prefs.UserSettings
import com.mihaicrisan.busucluj.data.prefs.rememberUserSettings
import com.mihaicrisan.busucluj.design.Busu
import com.mihaicrisan.busucluj.design.BusuTheme
import com.mihaicrisan.busucluj.design.DS
import kotlinx.coroutines.launch

private enum class SettingsPage { Root, VinereaVerde }

/**
 * The settings destination — a plain list under a collapsing large title, with
 * the Vinerea Verde reminder on its own sub-page. Preferences are device-local
 * ([UserSettings]); enabling the reminder asks for notifications first and stays
 * off if that is refused.
 */
@Composable
fun SettingsScreen(
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    onNotificationToggle: (Boolean) -> Unit = {},
    settings: UserSettings = rememberUserSettings(),
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val appearance by settings.appearance.collectAsStateWithLifecycle(Appearance.SYSTEM)
    val vinereaVerde by settings.vinereaVerdeEnabled.collectAsStateWithLifecycle(false)
    val detailedMarkers by settings.detailedBusMarkers.collectAsStateWithLifecycle(false)

    fun enable(on: Boolean) {
        scope.launch { settings.setVinereaVerdeEnabled(on) }
        onNotificationToggle(on)
    }

    val requestNotifications = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted -> if (granted) enable(true) }

    SettingsContent(
        appearance = appearance,
        vinereaVerdeEnabled = vinereaVerde,
        detailedMarkersEnabled = detailedMarkers,
        onAppearanceChange = { scope.launch { settings.setAppearance(it) } },
        onDetailedMarkersChange = { scope.launch { settings.setDetailedBusMarkers(it) } },
        onVinereaVerdeChange = { on ->
            when {
                !on -> enable(false)
                context.canPostNotifications() -> enable(true)
                else -> requestNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        },
        onReplayOnboarding = {
            scope.launch { settings.setOnboarded(false) }
            onClose()
        },
        onClose = onClose,
        modifier = modifier,
    )
}

@Composable
private fun SettingsContent(
    appearance: Appearance,
    vinereaVerdeEnabled: Boolean,
    detailedMarkersEnabled: Boolean,
    onAppearanceChange: (Appearance) -> Unit,
    onDetailedMarkersChange: (Boolean) -> Unit,
    onVinereaVerdeChange: (Boolean) -> Unit,
    onReplayOnboarding: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var page by rememberSaveable { mutableStateOf(SettingsPage.Root) }
    BackHandler(enabled = page != SettingsPage.Root) { page = SettingsPage.Root }

    AnimatedContent(
        targetState = page,
        modifier = modifier.background(Busu.colors.screen),
        transitionSpec = {
            val forward = targetState == SettingsPage.VinereaVerde
            slideInHorizontally { if (forward) it else -it / 3 } togetherWith
                slideOutHorizontally { if (forward) -it / 3 else it }
        },
        label = "settings page",
    ) { current ->
        when (current) {
            SettingsPage.Root -> RootPage(
                appearance = appearance,
                detailedMarkersEnabled = detailedMarkersEnabled,
                onAppearanceChange = onAppearanceChange,
                onDetailedMarkersChange = onDetailedMarkersChange,
                onOpenVinereaVerde = { page = SettingsPage.VinereaVerde },
                onReplayOnboarding = onReplayOnboarding,
                onClose = onClose,
            )

            SettingsPage.VinereaVerde -> VinereaVerdePage(
                enabled = vinereaVerdeEnabled,
                onEnabledChange = onVinereaVerdeChange,
                onBack = { page = SettingsPage.Root },
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RootPage(
    appearance: Appearance,
    detailedMarkersEnabled: Boolean,
    onAppearanceChange: (Appearance) -> Unit,
    onDetailedMarkersChange: (Boolean) -> Unit,
    onOpenVinereaVerde: () -> Unit,
    onReplayOnboarding: () -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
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
            section(R.string.settings_section_map) {
                SwitchRow(
                    icon = SettingsIcons.Bus,
                    title = stringResource(R.string.settings_detailed_markers),
                    subtitle = stringResource(R.string.settings_detailed_markers_subtitle),
                    checked = detailedMarkersEnabled,
                    onCheckedChange = onDetailedMarkersChange,
                )
            }

            section(R.string.settings_section_appearance) {
                ThemeRow(selected = appearance, onSelect = onAppearanceChange)
            }

            section(R.string.settings_section_notifications) {
                SettingsRow(
                    icon = SettingsIcons.Leaf,
                    title = stringResource(R.string.settings_vinerea_verde_row),
                    trailing = SettingsIcons.ChevronRight,
                    onClick = onOpenVinereaVerde,
                )
            }

            section(R.string.settings_section_support) {
                SettingsRow(
                    icon = SettingsIcons.Help,
                    title = stringResource(R.string.settings_help),
                    trailing = SettingsIcons.OpenInNew,
                    onClick = { context.openUrl(AppLinks.HELP) },
                )
                RowDivider()
                SettingsRow(
                    icon = SettingsIcons.Feedback,
                    title = stringResource(R.string.settings_send_feedback),
                    trailing = SettingsIcons.OpenInNew,
                    onClick = { context.sendFeedback() },
                )
            }

            section(R.string.settings_section_about) {
                SettingsRow(
                    icon = SettingsIcons.Info,
                    title = stringResource(R.string.settings_version),
                    value = appVersion(),
                )
                RowDivider()
                SettingsRow(
                    icon = SettingsIcons.Shield,
                    title = stringResource(R.string.settings_privacy),
                    trailing = SettingsIcons.OpenInNew,
                    onClick = { context.openUrl(AppLinks.PRIVACY) },
                )
                RowDivider()
                SettingsRow(
                    icon = SettingsIcons.Document,
                    title = stringResource(R.string.settings_terms),
                    trailing = SettingsIcons.OpenInNew,
                    onClick = { context.openUrl(AppLinks.TERMS) },
                )
                Footnote(
                    text = stringResource(R.string.settings_footer_source),
                    modifier = Modifier.padding(horizontal = DS.Space.l, vertical = DS.Space.s),
                )
            }

            if (BuildConfig.DEBUG) {
                section(R.string.settings_section_debug) {
                    SettingsRow(
                        icon = SettingsIcons.Cloud,
                        title = stringResource(R.string.settings_debug_backend),
                        value = Uri.parse(BuildConfig.CONVEX_URL).host.orEmpty(),
                    )
                    RowDivider()
                    SettingsRow(
                        icon = SettingsIcons.Replay,
                        title = stringResource(R.string.settings_debug_replay_onboarding),
                        onClick = onReplayOnboarding,
                    )
                }
            }

            item(key = "signature") {
                Footnote(
                    text = stringResource(R.string.settings_signature),
                    modifier = Modifier.fillMaxWidth().padding(vertical = DS.Space.l),
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VinereaVerdePage(enabled: Boolean, onEnabledChange: (Boolean) -> Unit, onBack: () -> Unit) {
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
            SwitchRow(
                icon = SettingsIcons.Leaf,
                title = stringResource(R.string.settings_vinerea_verde),
                subtitle = stringResource(R.string.settings_vinerea_verde_footer),
                checked = enabled,
                onCheckedChange = onEnabledChange,
                modifier = Modifier.padding(top = DS.Space.s),
            )
        }
    }
}

@Composable
private fun BackButton(onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(imageVector = SettingsIcons.ArrowBack, contentDescription = stringResource(R.string.settings_back))
    }
}

/** An Android Settings-style section: a primary-coloured caption over plain rows. */
private fun LazyListScope.section(titleRes: Int, content: @Composable () -> Unit) {
    item(key = titleRes) {
        Column {
            Text(
                text = stringResource(titleRes),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(start = DS.Space.l, top = DS.Space.xl, bottom = DS.Space.s),
            )
            content()
        }
    }
}

/**
 * One plain row: monochrome icon, title, and either a trailing [value], a
 * [trailing] glyph, or a custom [trailingContent].
 */
@Composable
private fun SettingsRow(
    icon: ImageVector,
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    value: String? = null,
    trailing: ImageVector? = null,
    onClick: (() -> Unit)? = null,
    trailingContent: (@Composable () -> Unit)? = null,
) {
    ListItem(
        headlineContent = { Text(title) },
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
private fun SwitchRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    SettingsRow(
        icon = icon,
        title = title,
        modifier = modifier,
        subtitle = subtitle,
        onClick = { onCheckedChange(!checked) },
        trailingContent = { Switch(checked = checked, onCheckedChange = onCheckedChange) },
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

@Composable
private fun RowDivider() {
    HorizontalDivider(modifier = Modifier.padding(start = 56.dp), color = MaterialTheme.colorScheme.outlineVariant)
}

@Composable
private fun Footnote(text: String, modifier: Modifier = Modifier, textAlign: TextAlign? = null) {
    Text(
        text = text,
        modifier = modifier,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = textAlign,
    )
}

private fun appVersion() = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"

private object AppLinks {
    const val HELP = "https://busu-cluj.app/help"
    const val PRIVACY = "https://busu-cluj.app/privacy"
    const val TERMS = "https://busu-cluj.app/terms"
}

private fun Context.openUrl(url: String) {
    runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
}

private fun Context.sendFeedback() {
    val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:${getString(R.string.settings_feedback_email)}"))
        .putExtra(Intent.EXTRA_SUBJECT, getString(R.string.settings_feedback_email_subject))
        .putExtra(Intent.EXTRA_TEXT, getString(R.string.settings_feedback_email_body, appVersion()))
    runCatching { startActivity(intent) }
}

private fun Context.canPostNotifications(): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
    return checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
}

@PreviewLightDark
@Composable
private fun SettingsScreenPreview() {
    BusuTheme {
        var appearance by remember { mutableStateOf(Appearance.SYSTEM) }
        var reminder by remember { mutableStateOf(true) }
        var detailed by remember { mutableStateOf(false) }
        SettingsContent(
            appearance = appearance,
            vinereaVerdeEnabled = reminder,
            detailedMarkersEnabled = detailed,
            onAppearanceChange = { appearance = it },
            onDetailedMarkersChange = { detailed = it },
            onVinereaVerdeChange = { reminder = it },
            onReplayOnboarding = {},
            onClose = {},
        )
    }
}
