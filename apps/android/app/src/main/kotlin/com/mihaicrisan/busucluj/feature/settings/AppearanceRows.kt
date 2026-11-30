package com.mihaicrisan.busucluj.feature.settings

import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.core.os.LocaleListCompat
import com.mihaicrisan.busucluj.R
import com.mihaicrisan.busucluj.data.prefs.Appearance
import com.mihaicrisan.busucluj.design.Busu
import com.mihaicrisan.busucluj.design.SettingsIcons
import com.mihaicrisan.busucluj.telemetry.AnalyticsEvent
import com.mihaicrisan.busucluj.telemetry.Telemetry

/** "Theme" with the current value trailing; the menu drops from that value. */
@Composable
internal fun ThemeRow(selected: Appearance, onSelect: (Appearance) -> Unit) {
    MenuRow(
        icon = SettingsIcons.Contrast,
        title = stringResource(R.string.settings_theme),
        options = Appearance.entries,
        selected = selected,
        label = { stringResource(it.labelRes) },
        onSelect = onSelect,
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
internal fun LanguageRow() {
    val selected = remember { AppLanguage.current() }
    MenuRow(
        icon = SettingsIcons.Language,
        title = stringResource(R.string.settings_language),
        options = AppLanguage.entries,
        selected = selected,
        label = { it.label() },
        onSelect = { option ->
            if (option != selected) {
                Telemetry.track(AnalyticsEvent.SettingChanged("language", option.name.lowercase()))
                AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(option.tag))
            }
        },
    )
}

/**
 * A row whose [selected] value trails it and opens a menu of [options] from that
 * value, on the card surface. Material drops it below a row in the screen's upper
 * half and above one in the lower half.
 */
@Composable
private fun <T> MenuRow(
    icon: ImageVector,
    title: String,
    options: List<T>,
    selected: T,
    label: @Composable (T) -> String,
    onSelect: (T) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    SettingsRow(
        icon = icon,
        title = title,
        onClick = { expanded = true },
        trailingContent = {
            Box {
                Text(label(selected), style = MaterialTheme.typography.bodyMedium)
                DropdownMenu(
                    expanded = expanded,
                    onDismissRequest = { expanded = false },
                    containerColor = Busu.colors.cardInterior,
                ) {
                    options.forEach { option ->
                        DropdownMenuItem(
                            text = { Text(label(option)) },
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
