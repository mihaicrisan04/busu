package com.mihaicrisan.busucluj.plus

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import com.mihaicrisan.busucluj.telemetry.AnalyticsEvent
import com.mihaicrisan.busucluj.telemetry.Telemetry
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The icon on the home screen (BUSU-60). The system remembers the choice as
 * the one launcher alias that's on; this mirrors it for the screens and switches it.
 */
class AppIconStore(
    systemIcon: AppIcon,
    private val setSystemIcon: (AppIcon) -> Unit,
    private val confirmedAccess: suspend () -> PlusAccess?,
) {
    constructor(context: Context, confirmedAccess: suspend () -> PlusAccess?) : this(
        systemIcon = LauncherAliases.current(context.applicationContext),
        setSystemIcon = { LauncherAliases.wear(context.applicationContext, it) },
        confirmedAccess = confirmedAccess,
    )

    private val _current = MutableStateFlow(systemIcon)
    val current: StateFlow<AppIcon> = _current.asStateFlow()

    /** Someone picked [icon]. */
    fun select(icon: AppIcon) {
        if (icon != _current.value && wear(icon)) Telemetry.track(AnalyticsEvent.SettingChanged("app_icon", icon.id))
    }

    /** Back to the standard icon once the store says the current one's access is gone. */
    suspend fun reconcile() {
        val worn = _current.value
        if (worn == AppIcon.STANDARD) return
        val kept = worn.kept(confirmedAccess() ?: return)
        if (kept != worn) wear(kept)
    }

    private fun wear(icon: AppIcon): Boolean = runCatching { setSystemIcon(icon) }
        .onSuccess { _current.value = icon }
        .onFailure { Telemetry.report(it, "appIcon.set") }
        .isSuccess
}

/** The manifest's launcher aliases, one per [AppIcon]: exactly one is on. */
private object LauncherAliases {
    fun current(context: Context): AppIcon {
        val packages = context.packageManager
        // DEFAULT is the manifest's own state, where only the standard icon's alias is on
        val on = AppIcon.entries.filter {
            packages.getComponentEnabledSetting(component(context, it)) == PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        }
        val icon = on.firstOrNull() ?: AppIcon.STANDARD
        // a switch cut short below Android 13 leaves two aliases on
        if (on.size > 1) runCatching { wear(context, icon) }
        return icon
    }

    /** Turns [icon]'s alias on and the others off, without closing the app. */
    fun wear(context: Context, icon: AppIcon) {
        val packages = context.packageManager
        // the new alias first, so the launcher never sees an app without an entry
        val changes = (listOf(icon) + (AppIcon.entries - icon)).map { it to state(it == icon) }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packages.setComponentEnabledSettings(
                changes.map { (each, state) ->
                    PackageManager.ComponentEnabledSetting(component(context, each), state, PackageManager.DONT_KILL_APP)
                },
            )
        } else {
            changes.forEach { (each, state) ->
                packages.setComponentEnabledSetting(component(context, each), state, PackageManager.DONT_KILL_APP)
            }
        }
    }

    private fun state(on: Boolean) =
        if (on) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED

    private fun component(context: Context, icon: AppIcon) = ComponentName(context.packageName, icon.component)
}
