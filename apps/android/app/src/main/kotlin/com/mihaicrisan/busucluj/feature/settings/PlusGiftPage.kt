package com.mihaicrisan.busucluj.feature.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.mihaicrisan.busucluj.R
import com.mihaicrisan.busucluj.design.Busu
import com.mihaicrisan.busucluj.design.DS
import com.mihaicrisan.busucluj.design.SettingsIcons
import com.mihaicrisan.busucluj.design.reveal
import com.mihaicrisan.busucluj.feature.plus.AddWidgetGuideHost
import com.mihaicrisan.busucluj.feature.plus.PlusGiftIntro
import com.mihaicrisan.busucluj.feature.plus.PlusPalette
import com.mihaicrisan.busucluj.feature.plus.dayText
import com.mihaicrisan.busucluj.feature.plus.emphasized
import com.mihaicrisan.busucluj.feature.plus.rememberAddWidgetState
import com.mihaicrisan.busucluj.feature.whatsnew.WhatsNewIcons
import com.mihaicrisan.busucluj.widget.StationWidgetPreview
import com.mihaicrisan.busucluj.widget.WidgetShadowBleed
import com.mihaicrisan.busucluj.widget.widgetShadow
import java.time.Instant

/**
 * Settings → Busu+ while the gift runs: what the gift is, everything in Busu+,
 * the widgets to start with, and the plans for after [lastDay]. Settings pops it
 * once access stops being the gift. Twin of iOS `PlusGiftView`.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PlusGiftPage(lastDay: Instant, onSeePlans: () -> Unit, onBack: () -> Unit) {
    val day = dayText(lastDay)
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    Scaffold(
        modifier = Modifier.fillMaxSize().nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = Busu.colors.screen,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.plus_name)) },
                navigationIcon = { BackButton(onBack) },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Busu.colors.screen,
                    scrolledContainerColor = MaterialTheme.colorScheme.surface,
                ),
                scrollBehavior = scrollBehavior,
            )
        },
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(bottom = 48.dp),
        ) {
            PlusGiftIntro(
                lastDay = lastDay,
                message = stringResource(R.string.settings_gift_body, day),
                titleStyle = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.ExtraBold),
                modifier = Modifier.fillMaxWidth().padding(horizontal = DS.Space.xl).padding(top = DS.Space.s),
            )
            Everything(Modifier.padding(horizontal = DS.Space.l))
            StartWithWidgets(Modifier.padding(horizontal = DS.Space.l))
            Plans(day, onSeePlans, Modifier.fillMaxWidth().padding(horizontal = DS.Space.xl).padding(top = 40.dp))
        }
    }
}

/** The paywall's five slides as plain rows, in its order, like iOS. */
private val GiftFeatures = listOf(
    Triple(SettingsIcons.Pin, R.string.plus_slide_station_title, R.string.plus_slide_station_line),
    Triple(SettingsIcons.WidgetGrid, R.string.plus_slide_widgets_title, R.string.plus_slide_widgets_line),
    Triple(SettingsIcons.Phone, R.string.plus_slide_lock_screen_title, R.string.plus_slide_lock_screen_line),
    Triple(WhatsNewIcons.forId("notification"), R.string.plus_slide_live_title, R.string.plus_slide_live_line),
    Triple(SettingsIcons.AppIcon, R.string.plus_slide_icons_title, R.string.plus_slide_icons_line),
)

@Composable
private fun Everything(modifier: Modifier) {
    val strong = SpanStyle(fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
    SettingsSection(
        modifier = modifier,
        titleRes = R.string.settings_gift_everything,
        footer = {
            Text(
                emphasized(stringResource(R.string.plus_stays_free), strong),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
    ) {
        GiftFeatures.forEach { (icon, title, line) ->
            row {
                SettingsRow(
                    icon = icon,
                    title = stringResource(title),
                    subtitle = stringResource(line),
                    modifier = Modifier.semantics(mergeDescendants = true) {},
                )
            }
        }
    }
}

/** The real Station widget and the way to put one on the home screen: the launcher's pin sheet, or the guide where it can't pin. */
@Composable
private fun StartWithWidgets(modifier: Modifier) {
    val addWidget = rememberAddWidgetState()
    Column(modifier) {
        SectionCaption(stringResource(R.string.settings_gift_widgets_section))
        Text(
            stringResource(R.string.settings_gift_widgets_line),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = DS.Space.l).padding(bottom = 18.dp),
        )
        BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            StationWidgetPreview(
                Modifier
                    .clearAndSetSemantics {}
                    .reveal(shown = true, bleed = WidgetShadowBleed)
                    .widgetShadow(),
                width = minOf(PreviewWidth, maxWidth),
            )
        }
        FilledTonalButton(
            onClick = addWidget::open,
            modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = DS.Space.m),
            colors = ButtonDefaults.filledTonalButtonColors(
                containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f),
                contentColor = Busu.colors.deep,
            ),
        ) {
            Icon(
                if (addWidget.canPin) SettingsIcons.AddToHome else SettingsIcons.Help,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
            )
            Text(
                if (addWidget.canPin) stringResource(R.string.widgets_add_to_home) else addWidget.label,
                modifier = Modifier.padding(start = DS.Space.s),
            )
        }
    }
    AddWidgetGuideHost(addWidget)
}

private val PreviewWidth = 330.dp

/** "Want to keep it after 8 March, or support Busu?" and See plans, which opens the paywall. */
@Composable
private fun Plans(day: String, onSeePlans: () -> Unit, modifier: Modifier) {
    val accent = PlusPalette.colors.accent
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            stringResource(R.string.settings_gift_keep, day),
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Row(
            Modifier
                .clip(CircleShape)
                .clickable(onClickLabel = stringResource(R.string.plus_opens), role = Role.Button, onClick = onSeePlans)
                .heightIn(min = 48.dp)
                .padding(horizontal = DS.Space.m),
            horizontalArrangement = Arrangement.spacedBy(DS.Space.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(R.string.plus_see_plans),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = accent,
            )
            Icon(SettingsIcons.ChevronRight, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
        }
    }
}
