package com.mihaicrisan.busucluj.devtools

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.edit
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mihaicrisan.busucluj.data.TimetableStyle
import com.mihaicrisan.busucluj.design.SettingsIcons
import com.mihaicrisan.busucluj.feature.settings.SettingsRow
import com.mihaicrisan.busucluj.feature.settings.SwitchRow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The timetable style and hour rail picked in Settings → Developer, in their own store so Reset all leaves them alone. */
object TimetableStyleDebug {
    private const val KEY = "style"
    private const val RAIL_KEY = "hour_rail"
    private var flow: MutableStateFlow<TimetableStyle>? = null
    private var railFlow: MutableStateFlow<Boolean>? = null

    fun style(context: Context): StateFlow<TimetableStyle> = flow(context).asStateFlow()

    fun set(context: Context, style: TimetableStyle) {
        flow(context).value = style
        prefs(context).edit { putString(KEY, style.name) }
    }

    fun showsHourRail(context: Context): StateFlow<Boolean> = railFlow(context).asStateFlow()

    fun setShowsHourRail(context: Context, shows: Boolean) {
        railFlow(context).value = shows
        prefs(context).edit { putBoolean(RAIL_KEY, shows) }
    }

    private fun railFlow(context: Context): MutableStateFlow<Boolean> =
        railFlow ?: MutableStateFlow(prefs(context).getBoolean(RAIL_KEY, false)).also { railFlow = it }

    private fun flow(context: Context): MutableStateFlow<TimetableStyle> = flow ?: MutableStateFlow(
        prefs(context).getString(KEY, null)
            ?.let { saved -> TimetableStyle.entries.firstOrNull { it.name == saved } }
            ?: TimetableStyle.SHIPPING,
    ).also { flow = it }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences("debug_timetable", Context.MODE_PRIVATE)
}

private val StyleLabels = listOf(
    TimetableStyle.WHEELS to "Wheels only (new)",
    TimetableStyle.CLASSIC to "Wheels + table (classic)",
)

/** The style picked in Settings → Developer, persisted; WHEELS until changed. */
@Composable
fun rememberTimetableStyle(): TimetableStyle {
    val context = LocalContext.current
    val style by remember(context) { TimetableStyleDebug.style(context) }.collectAsStateWithLifecycle()
    return style
}

/** The hour rail under the drums, off until switched on in Settings → Developer. */
@Composable
fun rememberShowsHourRail(): Boolean {
    val context = LocalContext.current
    val shows by remember(context) { TimetableStyleDebug.showsHourRail(context) }.collectAsStateWithLifecycle()
    return shows
}

/** "Hour rail" switch: brings back the scrubbable rail under the drums. A row for a Developer `section`. */
@Composable
internal fun HourRailSwitch() {
    val context = LocalContext.current
    SwitchRow(
        icon = SettingsIcons.Table,
        title = "Hour rail",
        subtitle = "The scrubbable day under a line’s drums, with its Now chip. Off ships: the drums alone.",
        checked = rememberShowsHourRail(),
        onCheckedChange = { TimetableStyleDebug.setShowsHourRail(context, it) },
    )
}

/** "Timetable style" with a menu: "Wheels only (new)", "Wheels + table (classic)". A row for a Developer `section`. */
@Composable
internal fun TimetableStyleRow() {
    val context = LocalContext.current
    val style = rememberTimetableStyle()
    var expanded by remember { mutableStateOf(false) }
    SettingsRow(
        icon = SettingsIcons.Table,
        title = "Timetable style",
        subtitle = "How a line’s page shows its timetable.",
        onClick = { expanded = true },
        trailingContent = {
            Box {
                Text(StyleLabels.first { it.first == style }.second, style = MaterialTheme.typography.bodyMedium)
                DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                    StyleLabels.forEach { (option, label) ->
                        DropdownMenuItem(
                            text = { Text(label) },
                            onClick = {
                                TimetableStyleDebug.set(context, option)
                                expanded = false
                            },
                        )
                    }
                }
            }
        },
    )
}
