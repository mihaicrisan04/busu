package com.mihaicrisan.busucluj.devtools

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mihaicrisan.busucluj.BusuApplication
import com.mihaicrisan.busucluj.R
import com.mihaicrisan.busucluj.data.SemanticVersion
import com.mihaicrisan.busucluj.design.Busu
import com.mihaicrisan.busucluj.design.DS
import com.mihaicrisan.busucluj.feature.settings.BackButton
import com.mihaicrisan.busucluj.design.SettingsIcons
import com.mihaicrisan.busucluj.feature.settings.SettingsRow
import com.mihaicrisan.busucluj.feature.settings.section
import com.mihaicrisan.busucluj.feature.whatsnew.WhatsNewContent
import com.mihaicrisan.busucluj.feature.whatsnew.WhatsNewDemo
import com.mihaicrisan.busucluj.feature.whatsnew.WhatsNewIcons
import com.mihaicrisan.busucluj.feature.whatsnew.WhatsNewRules
import com.mihaicrisan.busucluj.feature.whatsnew.WhatsNewSheet
import com.mihaicrisan.busucluj.feature.whatsnew.WhatsNewStore
import com.mihaicrisan.busucluj.feature.whatsnew.WhatsNewTuning
import com.mihaicrisan.busucluj.feature.whatsnew.WhatsNewVariant
import kotlin.math.roundToInt

/**
 * Settings → Developer → What's New: show the sheet as any reader, replay the
 * update rules, and tune its content and timing. The same knobs ride along on the sheet's
 * own tune button. Twin of iOS `WhatsNewDevView`.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WhatsNewDevPage(onBack: () -> Unit) {
    var shown by remember { mutableStateOf<WhatsNewContent?>(null) }
    val lastSeen by WhatsNewStore.lastSeen.collectAsStateWithLifecycle()
    val tuning by WhatsNewDebug.tuning.collectAsStateWithLifecycle()
    val plusAccess by (LocalContext.current.applicationContext as BusuApplication).graph.plus.access.collectAsStateWithLifecycle()
    val pending = remember(lastSeen, tuning) { WhatsNewStore.pending }
    val sample = remember(lastSeen, tuning) {
        pending ?: WhatsNewStore.latest
            ?: WhatsNewDebug.demoFeed(WhatsNewDemo.FOUR)?.let { WhatsNewRules.latest(it, SemanticVersion.current, tuning.itemCap) }
    }

    Scaffold(
        containerColor = Busu.colors.screen,
        topBar = {
            TopAppBar(
                title = { Text("What’s New") },
                navigationIcon = { BackButton(onBack) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Busu.colors.screen),
            )
        },
    ) { padding ->
        LazyColumn(contentPadding = padding) {
            section(R.string.devtools_whats_new_show) {
                row {
                    SettingsRow(
                        icon = WhatsNewIcons.forId("new"),
                        title = "Show What’s New",
                        subtitle = sample?.let { "${it.items.size} items, ${it.version}, as ${tuning.variant?.event ?: "this access"}" },
                        onClick = { shown = sample },
                    )
                }
            }
            section(
                R.string.devtools_whats_new_rules,
                footer = {
                    Text(
                        "After simulating, close Settings: the sheet comes up once the map settles. Demo content counts as this build's release.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
            ) {
                row { SettingsRow(DevIcons.Inbox, "Last seen (this build is ${SemanticVersion.current})", value = lastSeen ?: "none") }
                row {
                    SettingsRow(
                        DevIcons.Signal,
                        "Next map launch shows",
                        value = pending?.let { "${it.version}, ${it.items.size} items" } ?: "nothing",
                    )
                }
                row {
                    SettingsRow(
                        icon = SettingsIcons.Replay,
                        title = "Simulate an update",
                        subtitle = "As if updating from before What’s New existed",
                        onClick = { WhatsNewStore.setLastSeen("0") },
                    )
                }
                row {
                    SettingsRow(
                        icon = SettingsIcons.Replay,
                        title = "Simulate an update from the previous minor",
                        onClick = { WhatsNewStore.setLastSeen(SemanticVersion.current.previousMinor) },
                    )
                }
                row {
                    SettingsRow(
                        icon = SettingsIcons.Check,
                        title = "Mark this version seen",
                        subtitle = "Like a fresh install: nothing shows",
                        onClick = WhatsNewStore::markSeen,
                    )
                }
            }
            whatsNewTuningSections()
        }
    }

    shown?.let { WhatsNewSheet(it, plusAccess, onDismiss = { shown = null }) }
}

/** The sheet's tune button: the knobs over the bottom half, the sheet still showing above. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WhatsNewTuneButton(modifier: Modifier) {
    var open by remember { mutableStateOf(false) }
    IconButton(onClick = { open = true }, modifier = modifier) {
        Icon(DevIcons.Tune, contentDescription = "Tune", tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (open) {
        ModalBottomSheet(onDismissRequest = { open = false }, containerColor = Busu.colors.screen, scrimColor = Color.Transparent) {
            LazyColumn { whatsNewTuningSections() }
        }
    }
}

/** Every What's New knob, as settings sections. Changes apply live and persist. */
private fun LazyListScope.whatsNewTuningSections() {
    section(R.string.devtools_whats_new_content) {
        row {
            TuningMenu(DevIcons.Inbox, "Read as", listOf(null) + WhatsNewVariant.entries, { it.variant }, { it?.event ?: "access" }) { t, v ->
                t.copy(variant = v)
            }
        }
        row { TuningSlider("Show from item", "", 1f..4f, 1f, { it.startItem + 1f }) { t, v -> t.copy(startItem = v.roundToInt() - 1) } }
        row { TuningSlider("At most", "items", 1f..6f, 1f, { it.itemCap.toFloat() }) { t, v -> t.copy(itemCap = v.roundToInt()) } }
        row { TuningMenu(DevIcons.Inbox, "Demo content", WhatsNewDemo.entries, { it.demo }, { it.name.lowercase() }) { t, v -> t.copy(demo = v) } }
    }
    section(R.string.devtools_whats_new_motion) {
        // the beat always lands inside the fill
        row {
            TuningSlider("Tab fill", "ms", 500f..12000f, 100f, { it.fillMillis.toFloat() }) { t, v ->
                t.copy(fillMillis = v.roundToInt(), beatAtMillis = minOf(t.beatAtMillis, v.roundToInt() - 100))
            }
        }
        row {
            TuningSlider("Graphic beat at", "ms", 0f..11900f, 100f, { it.beatAtMillis.toFloat() }) { t, v ->
                t.copy(beatAtMillis = minOf(v.roundToInt(), t.fillMillis - 100))
            }
        }
        row {
            TuningSlider("Delay after the map settles", "ms", 0f..3000f, 100f, { it.showDelayMillis.toFloat() }) { t, v ->
                t.copy(showDelayMillis = v.roundToInt())
            }
        }
    }
    section(R.string.devtools_whats_new_reset) {
        row {
            val tuning by WhatsNewDebug.tuning.collectAsStateWithLifecycle()
            SettingsRow(
                icon = DevIcons.Restore,
                title = "Reset to shipping defaults",
                onClick = WhatsNewDebug::reset.takeIf { tuning != WhatsNewTuning() },
            )
        }
    }
}

@Composable
private fun <T> TuningMenu(
    icon: ImageVector,
    title: String,
    options: List<T>,
    selected: (WhatsNewTuning) -> T,
    label: (T) -> String,
    update: (WhatsNewTuning, T) -> WhatsNewTuning,
) {
    val tuning by WhatsNewDebug.tuning.collectAsStateWithLifecycle()
    var expanded by remember { mutableStateOf(false) }
    SettingsRow(
        icon = icon,
        title = title,
        onClick = { expanded = true },
        trailingContent = {
            Box {
                Text(label(selected(tuning)), style = MaterialTheme.typography.bodyMedium)
                DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                    options.forEach { option ->
                        DropdownMenuItem(
                            text = { Text(label(option)) },
                            onClick = {
                                WhatsNewDebug.update { update(it, option) }
                                expanded = false
                            },
                        )
                    }
                }
            }
        },
    )
}

@Composable
private fun TuningSlider(
    title: String,
    unit: String,
    range: ClosedFloatingPointRange<Float>,
    step: Float,
    value: (WhatsNewTuning) -> Float,
    update: (WhatsNewTuning, Float) -> WhatsNewTuning,
) {
    val tuning by WhatsNewDebug.tuning.collectAsStateWithLifecycle()
    Column {
        SettingsRow(icon = DevIcons.Ruler, title = title, value = "${value(tuning).roundToInt()} $unit".trim())
        Slider(
            value = value(tuning),
            onValueChange = { raw -> WhatsNewDebug.update { update(it, (raw / step).roundToInt() * step) } },
            valueRange = range,
            steps = ((range.endInclusive - range.start) / step).roundToInt() - 1,
            modifier = Modifier.padding(start = DS.Space.l, end = DS.Space.l, bottom = DS.Space.s),
        )
    }
}
