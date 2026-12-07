package com.mihaicrisan.busucluj.devtools

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mihaicrisan.busucluj.BuildConfig
import com.mihaicrisan.busucluj.BusuApplication
import com.mihaicrisan.busucluj.R
import com.mihaicrisan.busucluj.data.AppGate
import com.mihaicrisan.busucluj.data.AppGateOverride
import com.mihaicrisan.busucluj.data.LiveStatus
import com.mihaicrisan.busucluj.data.StateOverride
import com.mihaicrisan.busucluj.design.BrandTone
import com.mihaicrisan.busucluj.design.Busu
import com.mihaicrisan.busucluj.design.DS
import com.mihaicrisan.busucluj.design.SettingsIcons
import com.mihaicrisan.busucluj.design.pathIcon
import com.mihaicrisan.busucluj.design.BusuIcons
import com.mihaicrisan.busucluj.feature.settings.SettingsPageScaffold
import com.mihaicrisan.busucluj.feature.settings.SettingsRow
import com.mihaicrisan.busucluj.feature.settings.SwitchRow
import com.mihaicrisan.busucluj.feature.settings.card
import com.mihaicrisan.busucluj.feature.settings.section
import com.mihaicrisan.busucluj.feature.status.VinereaVerdeAnnouncement
import com.mihaicrisan.busucluj.feature.tips.TipStore
import com.mihaicrisan.busucluj.feature.whatsnew.WhatsNewIcons
import com.mihaicrisan.busucluj.map.cluster.VehicleClusterEngine
import kotlin.math.roundToInt

/** The live statuses Settings can pin, "Off" following the real one. */
private val ForcedStatuses = listOf(
    null to "Off (real)",
    LiveStatus.LOADING to "Loading",
    LiveStatus.OFFLINE to "Offline",
    LiveStatus.ASLEEP to "Night",
)

/** The brand tones Settings can pin, "Off" following the day. */
private val ForcedTones = listOf(
    null to "Off (real day)",
    BrandTone.GREEN to "Green",
    BrandTone.PURPLE to "Purple",
)

/** The app gate screens Settings can force, "Off" following status.json. */
private val ForcedGates = listOf(
    null to "Off (real)",
    AppGateOverride.UPDATE_REQUIRED to "Update required",
    AppGateOverride.MAINTENANCE to "Maintenance",
)

/** The root's one-row card into the Developer page; debug builds only. */
internal fun LazyListScope.developerRow(onOpen: () -> Unit) {
    card(key = "developer") {
        row {
            SettingsRow(icon = DevIcons.Code, title = "Developer", trailing = BusuIcons.ChevronRight, onClick = onOpen)
        }
    }
}

/**
 * Settings → Developer: the backend and the onboarding and location resets, then
 * the overrides that pin the real screens in a loading, empty, night, offline or
 * app gate state or the Friday green, and the ways into the gallery of every
 * state, the What's New tools and the Busu+ paywall tools.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DeveloperPage(
    onBack: () -> Unit,
    onReplayOnboarding: () -> Unit,
    onOpenGallery: () -> Unit,
    onOpenWhatsNew: () -> Unit,
    onOpenPlus: () -> Unit,
    onCloseSettings: () -> Unit,
) {
    val context = LocalContext.current
    SettingsPageScaffold(title = "Developer", onBack = onBack) { padding ->
        LazyColumn(contentPadding = PaddingValues(top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding() + DS.Space.xl)) {
            section(R.string.devtools_section_debug) {
                row {
                    SettingsRow(
                        icon = DevIcons.Cloud,
                        title = stringResource(R.string.devtools_backend),
                        value = BuildConfig.CONVEX_URL.toUri().host.orEmpty(),
                    )
                }
                row {
                    SettingsRow(
                        icon = DevIcons.Replay,
                        title = stringResource(R.string.devtools_replay_onboarding),
                        onClick = onReplayOnboarding,
                    )
                }
                row {
                    SettingsRow(
                        icon = DevIcons.LocationOff,
                        title = stringResource(R.string.devtools_location_permission),
                        trailing = SettingsIcons.OpenInNew,
                        onClick = { context.openAppSettings() },
                    )
                }
            }

            section(R.string.devtools_section) {
                row {
                    SettingsRow(
                        icon = DevIcons.Grid,
                        title = "State gallery",
                        subtitle = "Every loading, empty, night, offline and app gate state on one page.",
                        onClick = onOpenGallery,
                    )
                }
                row {
                    SettingsRow(
                        icon = WhatsNewIcons.forId("new"),
                        title = "What’s New",
                        subtitle = "Show the sheet, replay the update rules and tune every knob.",
                        onClick = onOpenWhatsNew,
                    )
                }
                row {
                    SettingsRow(
                        icon = DevIcons.Lock,
                        title = "Busu+ paywall",
                        subtitle = "Open the paywall in any state, force access, move the gift's end.",
                        onClick = onOpenPlus,
                    )
                }
                row {
                    SettingsRow(
                        icon = SettingsIcons.Leaf,
                        title = "Show Vinerea Verde pill",
                        subtitle = "On the map now, whatever the day, even if it showed today.",
                        onClick = {
                            VinereaVerdeAnnouncement.requestPreview()
                            onCloseSettings()
                        },
                    )
                }
                row {
                    OverrideMenuRow(
                        icon = SettingsIcons.Leaf,
                        title = "Force Vinerea Verde green",
                        subtitle = "The whole app turns green, or stays purple, whatever the day.",
                        options = ForcedTones,
                        selected = { it.brandTone },
                        update = { override, tone -> override.copy(brandTone = tone) },
                    )
                }
                row {
                    OverrideMenuRow(
                        icon = DevIcons.Signal,
                        title = "Force live status",
                        subtitle = "The map pill, its buses and the station sheets follow it.",
                        options = ForcedStatuses,
                        selected = { it.liveStatus },
                        update = { override, status -> override.copy(liveStatus = status) },
                    )
                }
                row {
                    OverrideMenuRow(
                        icon = DevIcons.Lock,
                        title = "Force app gate",
                        subtitle = "Covers the whole app right away. Quit the app to lift it.",
                        options = ForcedGates,
                        selected = { it.appGate },
                        update = { override, gate -> override.copy(appGate = gate) },
                    )
                }
                row { StatusUrlRow() }
                row {
                    OverrideSwitch(
                        icon = DevIcons.Hourglass,
                        title = "Hold loading",
                        subtitle = "Skeletons and the loading pill stay up after data arrives.",
                        checked = { it.holdLoading },
                        update = { override, on -> override.copy(holdLoading = on) },
                    )
                }
                row {
                    OverrideSwitch(
                        icon = DevIcons.Inbox,
                        title = "Force empty",
                        subtitle = "No arrivals at stations, favourites hidden, no line has a timetable.",
                        checked = { it.forceEmpty },
                        update = { override, on -> override.copy(forceEmpty = on) },
                    )
                }
                row {
                    OverrideSwitch(
                        icon = DevIcons.Grid,
                        title = "Force add-widget guide",
                        subtitle = "“Add a widget” explains the steps, as on a launcher that can’t pin.",
                        checked = { it.forceAddWidgetGuide },
                        update = { override, on -> override.copy(forceAddWidgetGuide = on) },
                    )
                }
                row {
                    SettingsRow(
                        icon = DevIcons.Replay,
                        title = "Reset tips",
                        subtitle = "Every tip can show again, right away.",
                        onClick = TipStore::reset,
                    )
                }
                row { MapScaleSwitch() }
                row { SoloCutoffRow() }
                row {
                    val override by DebugOverrides.state.collectAsStateWithLifecycle()
                    SettingsRow(
                        icon = DevIcons.Restore,
                        title = "Reset all",
                        onClick = DebugOverrides::reset.takeIf { override != StateOverride() },
                    )
                }
            }
        }
    }
}

private fun Context.openAppSettings() {
    runCatching {
        startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
    }
}

@Composable
private fun <T> OverrideMenuRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    options: List<Pair<T, String>>,
    selected: (StateOverride) -> T,
    update: (StateOverride, T) -> StateOverride,
) {
    val override by DebugOverrides.state.collectAsStateWithLifecycle()
    var expanded by remember { mutableStateOf(false) }
    SettingsRow(
        icon = icon,
        title = title,
        subtitle = subtitle,
        onClick = { expanded = true },
        trailingContent = {
            Box {
                Text(options.first { it.first == selected(override) }.second, style = MaterialTheme.typography.bodyMedium)
                DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                    options.forEach { (option, label) ->
                        DropdownMenuItem(
                            text = { Text(label) },
                            onClick = {
                                DebugOverrides.update { update(it, option) }
                                expanded = false
                            },
                        )
                    }
                }
            }
        },
    )
}

/** Points the app gate at another status.json, checked right away. */
@Composable
private fun StatusUrlRow() {
    val override by DebugOverrides.state.collectAsStateWithLifecycle()
    val gate = (LocalContext.current.applicationContext as BusuApplication).graph.appGate
    var editing by remember { mutableStateOf(false) }
    fun save(url: String) {
        DebugOverrides.update { it.copy(statusUrl = url) }
        gate.check()
        editing = false
    }
    SettingsRow(
        icon = DevIcons.Link,
        title = "Status URL",
        subtitle = override.statusUrl.ifBlank { "Empty reads the live one." },
        onClick = { editing = true },
    )
    if (editing) {
        var draft by remember { mutableStateOf(override.statusUrl) }
        AlertDialog(
            onDismissRequest = { editing = false },
            title = { Text("Status URL") },
            text = {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    placeholder = { Text(AppGate.STATUS_URL) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                )
            },
            confirmButton = {
                TextButton(onClick = { save(draft.trim()) }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { save("") }) { Text("Use live") }
            },
        )
    }
}

@Composable
private fun OverrideSwitch(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: (StateOverride) -> Boolean,
    update: (StateOverride, Boolean) -> StateOverride,
) {
    val override by DebugOverrides.state.collectAsStateWithLifecycle()
    SwitchRow(
        icon = icon,
        title = title,
        subtitle = subtitle,
        checked = checked(override),
        onCheckedChange = { on -> DebugOverrides.update { update(it, on) } },
    )
}

@Composable
private fun MapScaleSwitch() {
    val tuning by DebugOverrides.mapTuning.collectAsStateWithLifecycle()
    SwitchRow(
        icon = DevIcons.Ruler,
        title = "Map zoom readout",
        subtitle = "Metres per dp, metres across and whether buses cluster, under the settings button.",
        checked = tuning.showsMapScale,
        onCheckedChange = { on -> DebugOverrides.updateMapTuning { it.copy(showsMapScale = on) } },
    )
}

/** Tunes the cluster engine's solo cut-off; the map re-clusters as it moves. */
@Composable
private fun SoloCutoffRow() {
    val tuning by DebugOverrides.mapTuning.collectAsStateWithLifecycle()
    val shipping = VehicleClusterEngine.SOLO_BELOW_METERS_PER_UNIT
    Column {
        SettingsRow(
            icon = DevIcons.Grid,
            title = "Solo cut-off",
            subtitle = "Zoomed in past this, every bus is its own marker.",
            value = String.format(LocalConfiguration.current.locales[0], "%.1f m/dp", tuning.soloCutoff),
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = DS.Space.l, end = DS.Space.s, bottom = DS.Space.s),
        ) {
            Slider(
                value = tuning.soloCutoff.toFloat(),
                onValueChange = { value ->
                    DebugOverrides.updateMapTuning { it.copy(soloCutoff = (value * 10).roundToInt() / 10.0) }
                },
                valueRange = SoloCutoffRange,
                steps = SoloCutoffSteps,
                modifier = Modifier.weight(1f),
            )
            IconButton(
                onClick = { DebugOverrides.updateMapTuning { it.copy(soloCutoff = shipping) } },
                enabled = tuning.soloCutoff != shipping,
            ) {
                Icon(DevIcons.Restore, contentDescription = "Reset to $shipping m/dp")
            }
        }
    }
}

private val SoloCutoffRange = 0.4f..3.0f

/** 0.1 m/dp apart across [SoloCutoffRange]. */
private val SoloCutoffSteps = 25

internal object DevIcons {
    val Grid by pathIcon(
        "M3,3v8h8V3H3zM9,9H5V5h4v4zM3,13v8h8v-8H3zM9,19H5v-4h4v4zM13,3v8h8V3h-8zM19,9h-4V5h4v4zM13,13v8h8v-8h-8z" +
            "M19,19h-4v-4h4v4z",
    )
    val Signal by pathIcon(
        "M7.76,16.24C6.67,15.16 6,13.66 6,12s0.67,-3.16 1.76,-4.24l1.42,1.42C8.45,9.9 8,10.9 8,12c0,1.1 0.45,2.1 " +
            "1.17,2.83l-1.41,1.41zM16.24,16.24l-1.42,-1.42C15.55,14.1 16,13.1 16,12c0,-1.1 -0.45,-2.1 -1.17,-2.83" +
            "l1.41,-1.41C17.33,8.84 18,10.34 18,12s-0.67,3.16 -1.76,4.24zM12,10c-1.1,0 -2,0.9 -2,2s0.9,2 2,2 2,-0.9 " +
            "2,-2 -0.9,-2 -2,-2z",
    )
    val Hourglass by pathIcon(
        "M6,2v6h0.01L6,8.01 10,12l-4,4 0.01,0.01H6V22h12v-5.99h-0.01L18,16l-4,-4 4,-3.99 -0.01,-0.01H18V2H6z" +
            "M16,16.5V20H8v-3.5l4,-4 4,4zM12,11.5l-4,-4V4h8v3.5l-4,4z",
    )
    val Inbox by pathIcon(
        "M19,3H4.99C3.88,3 3.01,3.89 3.01,5L3,19c0,1.1 0.88,2 1.99,2H19c1.1,0 2,-0.9 2,-2V5c0,-1.11 -0.9,-2 -2,-2z" +
            "M19,15h-4c0,1.66 -1.35,3 -3,3s-3,-1.34 -3,-3H4.99V5H19v10z",
    )
    val Lock by pathIcon(
        "M18,8h-1V6c0,-2.76 -2.24,-5 -5,-5S7,3.24 7,6v2H6c-1.1,0 -2,0.9 -2,2v10c0,1.1 0.9,2 2,2h12c1.1,0 2,-0.9 2,-2V10" +
            "c0,-1.1 -0.9,-2 -2,-2zM12,17c-1.1,0 -2,-0.9 -2,-2s0.9,-2 2,-2 2,0.9 2,2 -0.9,2 -2,2zM15.1,8H8.9V6c0,-1.71 " +
            "1.39,-3.1 3.1,-3.1 1.71,0 3.1,1.39 3.1,3.1v2z",
    )
    val Link by pathIcon(
        "M3.9,12c0,-1.71 1.39,-3.1 3.1,-3.1h4V7H7c-2.76,0 -5,2.24 -5,5s2.24,5 5,5h4v-1.9H7c-1.71,0 -3.1,-1.39 -3.1,-3.1z" +
            "M8,13h8v-2H8v2zM17,7h-4v1.9h4c1.71,0 3.1,1.39 3.1,3.1s-1.39,3.1 -3.1,3.1h-4V17h4c2.76,0 5,-2.24 5,-5s-2.24,-5 -5,-5z",
    )
    val Ruler by pathIcon(
        "M21,6H3C1.9,6 1,6.9 1,8v8c0,1.1 0.9,2 2,2h18c1.1,0 2,-0.9 2,-2V8c0,-1.1 -0.9,-2 -2,-2zM21,16H3V8h2v4h2V8h2v4h2V8h2v4" +
            "h2V8h2v4h2V8h2v8z",
    )
    val Tune by pathIcon(
        "M3,17v2h6v-2H3zM3,5v2h10V5H3zM13,21v-2h8v-2h-8v-2h-2v6h2zM7,9v2H3v2h4v2h2V9H7zM21,13v-2H11v2h10z" +
            "M15,9h2V7h4V5h-4V3h-2v6z",
    )
    val Restore by pathIcon(
        "M12,3c-4.97,0 -9,4.03 -9,9H0l4,4 4,-4H5c0,-3.87 3.13,-7 7,-7s7,3.13 7,7 -3.13,7 -7,7c-1.93,0 -3.68,-0.79 " +
            "-4.94,-2.06l-1.42,1.42C8.27,19.99 10.51,21 12,21c4.97,0 9,-4.03 9,-9s-4.03,-9 -9,-9z",
    )

    val Cloud by pathIcon(
        "M19.35,10.04C18.67,6.59 15.64,4 12,4 9.11,4 6.6,5.64 5.35,8.04 2.34,8.36 0,10.91 0,14c0,3.31 2.69,6 6,6h13" +
            "c2.76,0 5,-2.24 5,-5 0,-2.64 -2.05,-4.78 -4.65,-4.96z",
    )
    val Replay by pathIcon(
        "M12,5V1L7,6l5,5V7c3.31,0 6,2.69 6,6s-2.69,6 -6,6 -6,-2.69 -6,-6H4c0,4.42 3.58,8 8,8s8,-3.58 8,-8 -3.58,-8 -8,-8z",
    )
    val LocationOff by pathIcon(
        "M12,6.5c1.38,0 2.5,1.12 2.5,2.5 0,0.74 -0.33,1.39 -0.83,1.85l3.63,3.63c0.98,-1.86 1.7,-3.8 1.7,-5.48 " +
            "0,-3.87 -3.13,-7 -7,-7 -1.98,0 -3.76,0.83 -5.04,2.15l3.19,3.19c0.46,-0.52 1.11,-0.84 1.85,-0.84z" +
            "M16.37,16.1l-4.63,-4.63 -0.11,-0.11L3.27,3 2,4.27l3.18,3.18C5.07,7.95 5,8.47 5,9c0,5.25 7,13 7,13" +
            "s1.67,-1.85 3.38,-4.35L18.73,21 20,19.73l-3.63,-3.63z",
    )
    val Code by pathIcon("M9.4,16.6L4.8,12l4.6,-4.6L8,6l-6,6 6,6 1.4,-1.4zM14.6,16.6l4.6,-4.6 -4.6,-4.6L16,6l6,6 -6,6 -1.4,-1.4z")
}
