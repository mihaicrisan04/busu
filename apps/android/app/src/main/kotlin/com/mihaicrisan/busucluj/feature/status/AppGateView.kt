package com.mihaicrisan.busucluj.feature.status

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import com.mihaicrisan.busucluj.R
import com.mihaicrisan.busucluj.data.AppGate
import com.mihaicrisan.busucluj.data.AppGateScreen
import com.mihaicrisan.busucluj.design.Busu
import com.mihaicrisan.busucluj.design.BusuTheme
import com.mihaicrisan.busucluj.design.DS
import com.mihaicrisan.busucluj.design.PrimaryButton
import com.mihaicrisan.busucluj.design.StampedIllustration
import com.mihaicrisan.busucluj.design.StatusIllustration
import com.mihaicrisan.busucluj.design.painter
import com.mihaicrisan.busucluj.notifications.FridayTrigger
import java.time.Instant
import java.time.format.DateTimeFormatter

/**
 * The update-required and maintenance screens: a stamped illustration, the why,
 * and one flat CTA pinned to the bottom. `BusuApp` draws it over everything and
 * makes it non-dismissable. Twin of iOS `AppGateView`.
 */
@Composable
fun AppGateView(
    screen: AppGateScreen,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    isChecking: Boolean = false,
) {
    val uriHandler = LocalUriHandler.current
    val reveal = remember { Animatable(0f) }
    LaunchedEffect(Unit) { reveal.animateTo(1f, DS.Motion.snappy()) }
    val update = screen == AppGateScreen.UpdateRequired

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Busu.colors.screen)
            .systemBarsPadding()
            .padding(start = DS.Space.xl, end = DS.Space.xl, bottom = DS.Space.l),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(DS.Space.l),
    ) {
        Spacer(Modifier.weight(1f))
        StampedIllustration(
            painter = (if (update) StatusIllustration.UPDATE else StatusIllustration.MAINTENANCE).painter(),
            glyphSize = 88.dp,
        )
        Column(
            modifier = Modifier.graphicsLayer {
                alpha = reveal.value
                translationY = (1f - reveal.value) * 8.dp.toPx()
            },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(DS.Space.s),
        ) {
            Text(
                text = stringResource(if (update) R.string.gate_update_title else R.string.gate_maintenance_title),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                text = message(screen),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            val until = (screen as? AppGateScreen.Maintenance)?.until
            if (until != null) {
                Text(
                    text = stringResource(R.string.gate_back_around, clujTime(until)),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = DS.Space.xs),
                )
            }
        }
        Spacer(Modifier.weight(1f))
        if (update) {
            PrimaryButton(onClick = { uriHandler.openUri(AppGate.STORE_URL) }) {
                Text(stringResource(R.string.gate_update_action), style = MaterialTheme.typography.titleLarge)
            }
        } else {
            PrimaryButton(onClick = { if (!isChecking) onRetry() }) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = stringResource(R.string.status_try_again),
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.alpha(if (isChecking) 0f else 1f),
                    )
                    if (isChecking) {
                        CircularProgressIndicator(Modifier.size(24.dp), color = LocalContentColor.current, strokeWidth = 2.5.dp)
                    }
                }
            }
        }
    }
}

@Composable
private fun message(screen: AppGateScreen): String = when (screen) {
    AppGateScreen.UpdateRequired -> stringResource(R.string.gate_update_message)
    is AppGateScreen.Maintenance ->
        screen.message?.text(LocalConfiguration.current.locales[0].language)
            ?: stringResource(R.string.gate_maintenance_message)
}

private val ClujTime = DateTimeFormatter.ofPattern("HH:mm").withZone(FridayTrigger.zone)

/** The maintenance ETA as Cluj wall-clock time, 24-hour like every time in the app. */
private fun clujTime(instant: Instant): String = ClujTime.format(instant)

@PreviewLightDark
@Composable
private fun AppGateViewPreview() {
    BusuTheme {
        AppGateView(AppGateScreen.Maintenance(null, Instant.now().plusSeconds(5400)), onRetry = {})
    }
}
