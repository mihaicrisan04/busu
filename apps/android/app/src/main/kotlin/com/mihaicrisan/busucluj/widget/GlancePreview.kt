package com.mihaicrisan.busucluj.widget

import android.content.Context
import android.content.res.Configuration
import android.widget.FrameLayout
import android.widget.RemoteViews
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.viewinterop.AndroidView
import androidx.glance.appwidget.ExperimentalGlanceRemoteViewsApi
import androidx.glance.appwidget.GlanceRemoteViews
import com.mihaicrisan.busucluj.design.Busu

/**
 * Glance [content] rendered by the widget's own code, as the launcher would
 * show it at [size], in the app's theme and the context's language. It renders
 * again when [key] or either of those changes.
 */
@OptIn(ExperimentalGlanceRemoteViewsApi::class)
@Composable
fun GlancePreview(size: DpSize, key: Any?, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val dark = Busu.colors.isDark
    val views by produceState<RemoteViews?>(null, key, size, dark, context) {
        value = GlanceRemoteViews().compose(context.withNightMode(dark), size) { content() }.remoteViews
    }
    views?.let { remote ->
        AndroidView(
            factory = { FrameLayout(it) },
            update = { frame ->
                frame.removeAllViews()
                frame.addView(remote.apply(context.withNightMode(dark), frame))
            },
            modifier = Modifier.requiredSize(size).then(modifier),
        )
    }
}

/** The previews follow the app's theme, which can differ from the phone's. */
private fun Context.withNightMode(dark: Boolean): Context {
    val config = Configuration(resources.configuration)
    config.uiMode = (config.uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or
        if (dark) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
    return createConfigurationContext(config)
}
