package com.mihaicrisan.busucluj.feature.settings

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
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

private val Green = Color(0xFF34C759)
private val Red = Color(0xFFFF3B30)
private val Blue = Color(0xFF0A84FF)
private val Gray = Color(0xFF8E8E93)
private val Teal = Color(0xFF30B0C7)

/**
 * The settings surface — grouped, minimal, and presented by the host inside a
 * sheet, so it only asks to be closed. Preferences are device-local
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
    val floatingLabels by settings.floatingButtonLabels.collectAsStateWithLifecycle(true)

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
        floatingLabelsEnabled = floatingLabels,
        onAppearanceChange = { scope.launch { settings.setAppearance(it) } },
        onFloatingLabelsChange = { scope.launch { settings.setFloatingButtonLabels(it) } },
        onVinereaVerdeChange = { on ->
            when {
                !on -> enable(false)
                context.canPostNotifications() -> enable(true)
                else -> requestNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        },
        onClose = onClose,
        modifier = modifier,
    )
}

@Composable
private fun SettingsContent(
    appearance: Appearance,
    vinereaVerdeEnabled: Boolean,
    floatingLabelsEnabled: Boolean,
    onAppearanceChange: (Appearance) -> Unit,
    onFloatingLabelsChange: (Boolean) -> Unit,
    onVinereaVerdeChange: (Boolean) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    Column(modifier = modifier.fillMaxWidth().background(Busu.colors.screen).statusBarsPadding()) {
        TitleBar(onClose = onClose)
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = DS.Space.l)
                .padding(bottom = DS.Space.xl),
            verticalArrangement = Arrangement.spacedBy(DS.Space.l),
        ) {
            SettingsSection(
                title = stringResource(R.string.settings_section_appearance),
                footer = stringResource(R.string.settings_appearance_footer),
            ) {
                Column(
                    modifier = Modifier.padding(DS.Space.card),
                    verticalArrangement = Arrangement.spacedBy(DS.Space.m),
                ) {
                    RowLabel(
                        icon = SettingsIcons.Contrast,
                        tint = MaterialTheme.colorScheme.primary,
                        title = stringResource(R.string.settings_appearance),
                    )
                    AppearancePicker(selected = appearance, onSelect = onAppearanceChange)
                }
                RowDivider()
                SwitchRow(
                    icon = SettingsIcons.Capsule,
                    tint = Teal,
                    title = stringResource(R.string.settings_floating_labels),
                    subtitle = stringResource(R.string.settings_floating_labels_subtitle),
                    checked = floatingLabelsEnabled,
                    onCheckedChange = onFloatingLabelsChange,
                )
            }

            SettingsSection(
                title = stringResource(R.string.settings_section_notifications),
                footer = stringResource(R.string.settings_vinerea_verde_footer),
            ) {
                SwitchRow(
                    icon = SettingsIcons.Leaf,
                    tint = Green,
                    title = stringResource(R.string.settings_vinerea_verde),
                    subtitle = stringResource(R.string.settings_vinerea_verde_subtitle),
                    checked = vinereaVerdeEnabled,
                    onCheckedChange = onVinereaVerdeChange,
                )
            }

            SettingsSection(title = stringResource(R.string.settings_section_support)) {
                ActionRow(
                    icon = SettingsIcons.Bug,
                    tint = Red,
                    title = stringResource(R.string.settings_report_bug),
                    subtitle = stringResource(R.string.settings_report_bug_subtitle),
                    accessory = SettingsIcons.ChevronRight,
                    onClick = { context.reportBug() },
                )
                RowDivider()
                LinkRow(
                    icon = SettingsIcons.Help,
                    tint = Blue,
                    title = stringResource(R.string.settings_get_help),
                    subtitle = stringResource(R.string.settings_get_help_subtitle),
                    url = AppLinks.HELP,
                )
            }

            SettingsSection(title = stringResource(R.string.settings_section_about)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(DS.Space.card),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RowLabel(SettingsIcons.Info, Blue, stringResource(R.string.settings_version), modifier = Modifier.weight(1f))
                    Text(
                        text = appVersion(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                RowDivider()
                LinkRow(SettingsIcons.Shield, Green, stringResource(R.string.settings_privacy), url = AppLinks.PRIVACY)
                RowDivider()
                LinkRow(SettingsIcons.Document, Gray, stringResource(R.string.settings_terms), url = AppLinks.TERMS)
            }

            Footer()
        }
    }
}

@Composable
private fun TitleBar(onClose: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = DS.Space.s, end = DS.Space.l, top = DS.Space.m, bottom = DS.Space.m),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onClose) {
            Icon(
                imageVector = SettingsIcons.ArrowBack,
                contentDescription = stringResource(R.string.settings_back),
                tint = MaterialTheme.colorScheme.onBackground,
            )
        }
        Text(
            text = stringResource(R.string.settings_title),
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.weight(1f),
        )
    }
}

/** Header caption, a grouped card of rows, and an optional explanatory footer. */
@Composable
private fun SettingsSection(
    title: String,
    modifier: Modifier = Modifier,
    footer: String? = null,
    content: @Composable () -> Unit,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(DS.Space.s)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = DS.Space.xs),
        )
        val shape = RoundedCornerShape(DS.Radii.card)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Busu.colors.cardInterior, shape),
        ) {
            content()
        }
        if (footer != null) {
            Text(
                text = footer,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = DS.Space.xs),
            )
        }
    }
}

/** Flat three-way segmented control — the selected segment is a solid fill. */
@Composable
private fun AppearancePicker(selected: Appearance, onSelect: (Appearance) -> Unit) {
    val track = RoundedCornerShape(DS.Radii.pill)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceVariant, track)
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Appearance.entries.forEach { option ->
            val active = option == selected
            Box(
                modifier = Modifier
                    .weight(1f)
                    .background(
                        if (active) MaterialTheme.colorScheme.primary else Color.Transparent,
                        RoundedCornerShape(DS.Radii.pill - 2.dp),
                    )
                    .clickable { onSelect(option) }
                    .padding(vertical = DS.Space.s),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(option.labelRes),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                    color = if (active) {
                        MaterialTheme.colorScheme.onPrimary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
        }
    }
}

private val Appearance.labelRes: Int
    get() = when (this) {
        Appearance.SYSTEM -> R.string.settings_appearance_system
        Appearance.LIGHT -> R.string.settings_appearance_light
        Appearance.DARK -> R.string.settings_appearance_dark
    }

/** Leading icon + title, with the small descriptive subtitle in the plain font. */
@Composable
private fun RowLabel(
    icon: ImageVector,
    tint: Color,
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(DS.Space.m),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
        Column {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun SwitchRow(
    icon: ImageVector,
    tint: Color,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(DS.Space.card),
        horizontalArrangement = Arrangement.spacedBy(DS.Space.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RowLabel(icon, tint, title, Modifier.weight(1f), subtitle)
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = tint),
        )
    }
}

@Composable
private fun ActionRow(
    icon: ImageVector,
    tint: Color,
    title: String,
    accessory: ImageVector,
    onClick: () -> Unit,
    subtitle: String? = null,
) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(DS.Space.card),
        horizontalArrangement = Arrangement.spacedBy(DS.Space.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RowLabel(icon, tint, title, Modifier.weight(1f), subtitle)
        Icon(
            imageVector = accessory,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.outline,
            modifier = Modifier.size(16.dp),
        )
    }
}

/**
 * An outbound link — tappable once the destination is live, otherwise an honest
 * inert "Soon" placeholder rather than a dead domain.
 */
@Composable
private fun LinkRow(
    icon: ImageVector,
    tint: Color,
    title: String,
    url: String,
    subtitle: String? = null,
) {
    val context = LocalContext.current
    if (AppLinks.LIVE) {
        ActionRow(icon, tint, title, SettingsIcons.OpenInNew, { context.openUrl(url) }, subtitle)
    } else {
        Row(
            modifier = Modifier.fillMaxWidth().padding(DS.Space.card),
            horizontalArrangement = Arrangement.spacedBy(DS.Space.s),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RowLabel(icon, tint, title, Modifier.weight(1f), subtitle)
            SoonPill()
        }
    }
}

@Composable
private fun SoonPill() {
    Text(
        text = stringResource(R.string.settings_soon),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .background(MaterialTheme.colorScheme.surfaceVariant, CircleShape)
            .padding(horizontal = DS.Space.s, vertical = 3.dp),
    )
}

@Composable
private fun RowDivider() {
    HorizontalDivider(modifier = Modifier.padding(start = 48.dp), color = Busu.colors.cardBorder)
}

@Composable
private fun Footer() {
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = DS.Space.l),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(DS.Space.xs),
    ) {
        Box(
            modifier = Modifier
                .size(54.dp)
                .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(DS.Radii.badge)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_mode_bus),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(26.dp),
            )
        }
        Spacer(Modifier.height(DS.Space.xs))
        Text(
            text = stringResource(R.string.settings_footer_name),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Text(
            text = stringResource(R.string.settings_footer_source),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Text(
            text = stringResource(R.string.settings_footer_credit),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline,
        )
    }
}

@Composable
private fun appVersion() = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"

/**
 * Outbound links, in one place. [LIVE] flips on once the site and support inbox
 * exist; until then those rows render as "Soon".
 */
private object AppLinks {
    const val LIVE = false
    const val HELP = "https://busu-cluj.app/help"
    const val PRIVACY = "https://busu-cluj.app/privacy"
    const val TERMS = "https://busu-cluj.app/terms"
}

private fun Context.openUrl(url: String) {
    runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
}

private fun Context.reportBug() {
    val version = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"
    val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:${getString(R.string.settings_report_bug_email)}"))
        .putExtra(Intent.EXTRA_SUBJECT, getString(R.string.settings_report_bug_email_subject))
        .putExtra(Intent.EXTRA_TEXT, getString(R.string.settings_report_bug_email_body, version))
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
        var labels by remember { mutableStateOf(true) }
        SettingsContent(
            appearance = appearance,
            vinereaVerdeEnabled = reminder,
            floatingLabelsEnabled = labels,
            onAppearanceChange = { appearance = it },
            onFloatingLabelsChange = { labels = it },
            onVinereaVerdeChange = { reminder = it },
            onClose = {},
        )
    }
}
