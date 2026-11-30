package com.mihaicrisan.busucluj.feature.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import com.mihaicrisan.busucluj.R
import com.mihaicrisan.busucluj.design.Busu
import com.mihaicrisan.busucluj.design.DS
import com.mihaicrisan.busucluj.design.SettingsIcons
import com.mihaicrisan.busucluj.notifications.openNotificationSettings

/**
 * Vinerea Verde's free rides and the Friday reminder; Green on Fridays lives in
 * Appearance. With [notificationsDenied] the page says where to turn them back on.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FridayReminderPage(
    enabled: Boolean,
    notificationsDenied: Boolean,
    onEnabledChange: (Boolean) -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    Scaffold(
        containerColor = Busu.colors.screen,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_vinerea_verde)) },
                navigationIcon = { BackButton(onBack) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Busu.colors.screen),
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .verticalScroll(rememberScrollState()),
        ) {
            Column(
                modifier = Modifier.padding(horizontal = DS.Space.l, vertical = DS.Space.s),
                verticalArrangement = Arrangement.spacedBy(DS.Space.m),
            ) {
                Text(
                    text = stringResource(R.string.settings_vinerea_verde_headline),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = stringResource(R.string.settings_vinerea_verde_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Box(Modifier.padding(horizontal = DS.Space.l, vertical = DS.Space.s)) {
                SettingsSegment(segmentShape(0, 0)) {
                    SwitchRow(
                        icon = SettingsIcons.Leaf,
                        title = stringResource(R.string.settings_vinerea_verde),
                        subtitle = stringResource(R.string.settings_vinerea_verde_footer),
                        checked = enabled,
                        onCheckedChange = onEnabledChange,
                    )
                }
            }
            AnimatedVisibility(visible = notificationsDenied) {
                NotificationsDeniedNote(onOpenSettings = { context.openNotificationSettings() })
            }
        }
    }
}

@Composable
private fun NotificationsDeniedNote(onOpenSettings: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = DS.Space.l, vertical = DS.Space.s)
            .background(Busu.colors.cardInterior, segmentShape(0, 0))
            .padding(start = DS.Space.card, end = DS.Space.card, top = DS.Space.card, bottom = DS.Space.xs),
    ) {
        Text(
            text = stringResource(R.string.settings_notifications_denied),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        TextButton(onClick = onOpenSettings, modifier = Modifier.align(Alignment.End)) {
            Text(stringResource(R.string.settings_open_settings))
        }
    }
}
