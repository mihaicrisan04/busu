package com.mihaicrisan.busucluj.feature.whatsnew

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mihaicrisan.busucluj.R
import com.mihaicrisan.busucluj.data.SemanticVersion
import com.mihaicrisan.busucluj.design.Busu
import com.mihaicrisan.busucluj.design.DS
import com.mihaicrisan.busucluj.design.PrimaryButton
import com.mihaicrisan.busucluj.design.Stamp
import com.mihaicrisan.busucluj.design.rememberAnimationsEnabled
import com.mihaicrisan.busucluj.devtools.WhatsNewDebug
import com.mihaicrisan.busucluj.devtools.WhatsNewTuneButton
import com.mihaicrisan.busucluj.plus.PlusAccess
import com.mihaicrisan.busucluj.telemetry.AnalyticsEvent
import com.mihaicrisan.busucluj.telemetry.Telemetry
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * After an update: the stamped hero, what changed in a few rows, one flat CTA
 * and a link to the full changelog. The rows read the gift's wording or the
 * one after it, by [access]. A plain sheet, swiped away like any other
 * (BUSU-25). Debug builds carry a tune button that opens the knobs, so they
 * move the sheet live. Twin of iOS `WhatsNewSheet`.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WhatsNewSheet(content: WhatsNewContent, access: PlusAccess, onDismiss: () -> Unit) {
    val tuning by WhatsNewDebug.tuning.collectAsStateWithLifecycle()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val changelog = stringResource(R.string.settings_site_url) + "/changelog"
    val close: () -> Unit = { scope.launch { sheetState.hide() }.invokeOnCompletion { onDismiss() } }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Busu.colors.screen,
    ) {
        Box {
            Column(Modifier.navigationBarsPadding()) {
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = DS.Space.xl)
                        .padding(top = DS.Space.l, bottom = DS.Space.l),
                    verticalArrangement = Arrangement.spacedBy(DS.Space.xl),
                ) {
                    Reveal(tuning, index = 0) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(DS.Space.l),
                        ) {
                            StampHero(
                                stamp = WhatsNewStamp.of(content.hero, tuning.stamp),
                                label = tuning.versionStyle.label(content.version),
                                size = tuning.heroSize.dp,
                                tone = tuning.tone,
                            )
                            Header(content.version)
                        }
                    }
                    content.items.forEachIndexed { index, item ->
                        Reveal(tuning, index = index + 1) { ItemRow(item.copy(access), item.icon, tuning) }
                    }
                }
                Column(
                    modifier = Modifier.padding(horizontal = DS.Space.xl).padding(top = DS.Space.m, bottom = DS.Space.s),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    PrimaryButton(onClick = close) {
                        Text(stringResource(R.string.whats_new_continue), style = MaterialTheme.typography.titleMedium)
                    }
                    TextButton(onClick = {
                        Telemetry.track(AnalyticsEvent.WhatsNewChangelogOpened(content.version))
                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(changelog))) }
                    }) {
                        Text(stringResource(R.string.whats_new_all_changes), style = MaterialTheme.typography.titleSmall)
                    }
                }
            }
            WhatsNewTuneButton(Modifier.align(Alignment.TopEnd).padding(end = DS.Space.l))
        }
    }
}

@Composable
private fun Header(version: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(DS.Space.xs)) {
        Text(
            text = stringResource(R.string.whats_new_title),
            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.ExtraBold),
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            text = stringResource(R.string.whats_new_version, SemanticVersion.parse(version)?.short ?: version),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ItemRow(copy: WhatsNewFeed.Copy, icon: String, tuning: WhatsNewTuning) {
    val language = LocalConfiguration.current.locales[0].language
    Row(
        modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(DS.Space.l),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(44.dp), contentAlignment = Alignment.Center) {
            Stamp(tone = tuning.tone) {
                Icon(WhatsNewIcons.forId(icon), contentDescription = null, modifier = Modifier.size(tuning.iconSize.dp))
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(copy.title.text(language), style = MaterialTheme.typography.titleMedium)
            Text(
                text = copy.body.text(language),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Fades and lifts [content] in, staggered by [index]; a plain fade without system animations. */
@Composable
private fun Reveal(tuning: WhatsNewTuning, index: Int, content: @Composable () -> Unit) {
    val animate = rememberAnimationsEnabled()
    val progress = remember { Animatable(if (tuning.reveal) 0f else 1f) }
    LaunchedEffect(Unit) {
        delay(tuning.staggerMillis.toLong() * index)
        progress.animateTo(1f, DS.Motion.snappy())
    }
    Box(
        Modifier.graphicsLayer {
            alpha = progress.value
            translationY = if (animate) (1f - progress.value) * 8.dp.toPx() else 0f
        },
    ) { content() }
}
