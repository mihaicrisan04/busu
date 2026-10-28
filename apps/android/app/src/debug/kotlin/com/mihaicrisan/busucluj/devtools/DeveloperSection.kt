package com.mihaicrisan.busucluj.devtools

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mihaicrisan.busucluj.R
import com.mihaicrisan.busucluj.data.LiveStatus
import com.mihaicrisan.busucluj.data.StateOverride
import com.mihaicrisan.busucluj.feature.status.VinereaVerdeAnnouncement
import com.mihaicrisan.busucluj.feature.settings.SettingsIcons
import com.mihaicrisan.busucluj.feature.settings.SettingsRow
import com.mihaicrisan.busucluj.feature.settings.SwitchRow
import com.mihaicrisan.busucluj.feature.settings.section

/** The live statuses Settings can pin, "Off" following the real one. */
private val ForcedStatuses = listOf(
    null to "Off (real)",
    LiveStatus.LOADING to "Loading",
    LiveStatus.OFFLINE to "Offline",
    LiveStatus.ASLEEP to "Night",
)

/** Pins the real screens in a loading, empty, night or offline state, and opens the gallery of every state. */
internal fun LazyListScope.developerSection(onOpenGallery: () -> Unit, onClose: () -> Unit) {
    section(R.string.devtools_section) {
        row {
            SettingsRow(
                icon = DevIcons.Grid,
                title = "State gallery",
                subtitle = "Every loading, empty, night and offline state on one page.",
                onClick = onOpenGallery,
            )
        }
        row {
            SettingsRow(
                icon = SettingsIcons.Leaf,
                title = "Show Vinerea Verde pill",
                subtitle = "On the map now, whatever the day, even if it showed today.",
                onClick = {
                    VinereaVerdeAnnouncement.requestPreview()
                    onClose()
                },
            )
        }
        row { ForceLiveStatusRow() }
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
            val override by DebugOverrides.state.collectAsStateWithLifecycle()
            SettingsRow(
                icon = DevIcons.Restore,
                title = "Reset all",
                onClick = DebugOverrides::reset.takeIf { override != StateOverride() },
            )
        }
    }
}

@Composable
private fun ForceLiveStatusRow() {
    val override by DebugOverrides.state.collectAsStateWithLifecycle()
    var expanded by remember { mutableStateOf(false) }
    SettingsRow(
        icon = DevIcons.Signal,
        title = "Force live status",
        subtitle = "The map pill, its buses and the station sheets follow it.",
        onClick = { expanded = true },
        trailingContent = {
            Box {
                Text(ForcedStatuses.first { it.first == override.liveStatus }.second, style = MaterialTheme.typography.bodyMedium)
                DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                    ForcedStatuses.forEach { (status, label) ->
                        DropdownMenuItem(
                            text = { Text(label) },
                            onClick = {
                                DebugOverrides.update { it.copy(liveStatus = status) }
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

private object DevIcons {
    val Grid = icon(
        "M3,3v8h8V3H3zM9,9H5V5h4v4zM3,13v8h8v-8H3zM9,19H5v-4h4v4zM13,3v8h8V3h-8zM19,9h-4V5h4v4zM13,13v8h8v-8h-8z" +
            "M19,19h-4v-4h4v4z",
    )
    val Signal = icon(
        "M7.76,16.24C6.67,15.16 6,13.66 6,12s0.67,-3.16 1.76,-4.24l1.42,1.42C8.45,9.9 8,10.9 8,12c0,1.1 0.45,2.1 " +
            "1.17,2.83l-1.41,1.41zM16.24,16.24l-1.42,-1.42C15.55,14.1 16,13.1 16,12c0,-1.1 -0.45,-2.1 -1.17,-2.83" +
            "l1.41,-1.41C17.33,8.84 18,10.34 18,12s-0.67,3.16 -1.76,4.24zM12,10c-1.1,0 -2,0.9 -2,2s0.9,2 2,2 2,-0.9 " +
            "2,-2 -0.9,-2 -2,-2z",
    )
    val Hourglass = icon(
        "M6,2v6h0.01L6,8.01 10,12l-4,4 0.01,0.01H6V22h12v-5.99h-0.01L18,16l-4,-4 4,-3.99 -0.01,-0.01H18V2H6z" +
            "M16,16.5V20H8v-3.5l4,-4 4,4zM12,11.5l-4,-4V4h8v3.5l-4,4z",
    )
    val Inbox = icon(
        "M19,3H4.99C3.88,3 3.01,3.89 3.01,5L3,19c0,1.1 0.88,2 1.99,2H19c1.1,0 2,-0.9 2,-2V5c0,-1.11 -0.9,-2 -2,-2z" +
            "M19,15h-4c0,1.66 -1.35,3 -3,3s-3,-1.34 -3,-3H4.99V5H19v10z",
    )
    val Restore = icon(
        "M12,3c-4.97,0 -9,4.03 -9,9H0l4,4 4,-4H5c0,-3.87 3.13,-7 7,-7s7,3.13 7,7 -3.13,7 -7,7c-1.93,0 -3.68,-0.79 " +
            "-4.94,-2.06l-1.42,1.42C8.27,19.99 10.51,21 12,21c4.97,0 9,-4.03 9,-9s-4.03,-9 -9,-9z",
    )

    private fun icon(pathData: String) = ImageVector.Builder("DevIcon", 24.dp, 24.dp, 24f, 24f)
        .addPath(PathParser().parsePathString(pathData).toNodes(), fill = SolidColor(Color.Black))
        .build()
}
