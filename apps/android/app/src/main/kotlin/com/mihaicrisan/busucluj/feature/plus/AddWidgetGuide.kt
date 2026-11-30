package com.mihaicrisan.busucluj.feature.plus

import android.appwidget.AppWidgetManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mihaicrisan.busucluj.R
import com.mihaicrisan.busucluj.design.Busu
import com.mihaicrisan.busucluj.design.BusuBottomSheet
import com.mihaicrisan.busucluj.design.DS
import com.mihaicrisan.busucluj.devtools.DebugOverrides
import com.mihaicrisan.busucluj.widget.BusuWidget
import com.mihaicrisan.busucluj.widget.WidgetSetupActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Asks the launcher to place a Station widget; true when it accepted the request (it then shows its own sheet).
 * Once placed, the station picker opens for it.
 */
private suspend fun Context.pinStationWidget(): Boolean = with(BusuWidget.STATION) {
    GlanceAppWidgetManager(this@pinStationWidget).requestPinGlanceAppWidget(
        receiver.java,
        preview = widget,
        successCallback = WidgetSetupActivity.afterPin(this@pinStationWidget),
    )
}

/** The "Add a widget" action of a screen: pins where the launcher can, else opens the guide. */
@Stable
class AddWidgetState internal constructor(
    val canPin: Boolean,
    guide: MutableState<Boolean>,
    private val scope: CoroutineScope,
    private val pin: suspend () -> Boolean,
) {
    /** The guide sheet is up. */
    var showsGuide: Boolean by guide
        internal set

    /** "Add a widget" when it pins, "How to add a widget" when it explains. */
    val label: String
        @Composable get() = stringResource(if (canPin) R.string.widgets_section_add else R.string.add_widget_how)

    /** Pins the Station widget; the launcher then shows its sheet and, once placed, the station picker opens. A refusal opens the guide. */
    fun open() {
        if (!canPin) {
            showsGuide = true
            return
        }
        scope.launch { if (!pin()) showsGuide = true }
    }
}

/** The action's state; the guide stays up across a recreation. Developer → "Force add-widget guide" turns pinning off. */
@Composable
fun rememberAddWidgetState(): AddWidgetState {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val override by DebugOverrides.state.collectAsStateWithLifecycle()
    val launcherPins = remember(context) { AppWidgetManager.getInstance(context).isRequestPinAppWidgetSupported }
    val canPin = launcherPins && !override.forceAddWidgetGuide
    val guide = rememberSaveable { mutableStateOf(false) }
    return remember(context, scope, canPin) {
        AddWidgetState(
            canPin = canPin,
            guide = guide,
            scope = scope,
            pin = { context.pinStationWidget() },
        )
    }
}

/** Draws the guide sheet while [state] asks for it. Place it once per screen that offers the action. */
@Composable
fun AddWidgetGuideHost(state: AddWidgetState) {
    if (state.showsGuide) AddWidgetGuideSheet(onDismiss = { state.showsGuide = false })
}

/** How to add the Station widget by hand, as a Material bottom sheet: title, close, the three home screen steps. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddWidgetGuideSheet(onDismiss: () -> Unit) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val close: () -> Unit = { scope.launch { sheetState.hide() }.invokeOnCompletion { onDismiss() } }
    BusuBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(start = DS.Space.l, end = DS.Space.l, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(DS.Space.m),
        ) {
            Row(Modifier.padding(start = DS.Space.s, end = DS.Space.xs), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.widgets_section_add),
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f).semantics { heading() },
                )
                IconButton(
                    onClick = close,
                    modifier = Modifier.size(40.dp),
                    colors = IconButtonDefaults.iconButtonColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                ) {
                    Icon(
                        PlusIcons.Close,
                        contentDescription = stringResource(R.string.plus_close),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            Text(
                stringResource(R.string.add_widget_home_screen),
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = DS.Space.s, end = DS.Space.s, top = DS.Space.xs),
            )
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(Busu.colors.cardInterior, RoundedCornerShape(DS.Radii.card))
                    .padding(horizontal = DS.Space.card),
            ) {
                GuideSteps.forEachIndexed { index, step ->
                    if (index > 0) HorizontalDivider(thickness = 1.dp, color = Busu.colors.cardBorder)
                    GuideStep(index + 1, stringResource(step))
                }
            }
        }
    }
}

private val GuideSteps = listOf(R.string.widgets_step_hold, R.string.widgets_step_find, R.string.add_widget_step_station)

/** A numbered step, read as one: "1, Touch and hold…". */
@Composable
private fun GuideStep(number: Int, text: String) {
    Row(
        modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}.padding(vertical = DS.Space.card),
        horizontalArrangement = Arrangement.spacedBy(DS.Space.m),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(24.dp).background(MaterialTheme.colorScheme.onSurface, CircleShape), contentAlignment = Alignment.Center) {
            Text("$number", color = MaterialTheme.colorScheme.surface, style = plusType(13))
        }
        Text(
            text,
            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
    }
}
