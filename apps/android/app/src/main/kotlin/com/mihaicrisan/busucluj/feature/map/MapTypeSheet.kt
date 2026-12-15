package com.mihaicrisan.busucluj.feature.map

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mihaicrisan.busucluj.R
import com.mihaicrisan.busucluj.data.prefs.MapType
import com.mihaicrisan.busucluj.design.Busu
import com.mihaicrisan.busucluj.design.BusuBottomSheet
import com.mihaicrisan.busucluj.design.DS
import com.mihaicrisan.busucluj.feature.map.sheet.SheetCloseButton
import kotlinx.coroutines.launch

/**
 * Picks the base map from the map's map type button: one drawn map per type,
 * the current one outlined. A pick applies at once; the sheet stays until closed.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MapTypeSheet(selected: MapType, onSelect: (MapType) -> Unit, onDismiss: () -> Unit) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    BusuBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        MapTypePicker(
            selected = selected,
            onSelect = onSelect,
            onClose = { scope.launch { sheetState.hide() }.invokeOnCompletion { onDismiss() } },
        )
    }
}

/** The sheet's content: its title and close button over one drawn map per type, [selected] outlined. */
@Composable
internal fun MapTypePicker(selected: MapType, onSelect: (MapType) -> Unit, onClose: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    Column(
        Modifier.padding(horizontal = DS.Space.l).padding(bottom = DS.Space.xl),
        verticalArrangement = Arrangement.spacedBy(DS.Space.l),
    ) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Text(
                text = stringResource(R.string.map_type),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.semantics { heading() },
            )
            SheetCloseButton(onClose = onClose, modifier = Modifier.align(Alignment.CenterEnd))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(DS.Space.m)) {
            MapType.entries.forEach { type ->
                MapTypeOption(
                    type = type,
                    selected = type == selected,
                    onClick = {
                        if (type != selected) {
                            haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                            onSelect(type)
                        }
                    },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun MapTypeOption(type: MapType, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val accent = MaterialTheme.colorScheme.primary
    val outline by animateColorAsState(if (selected) accent else Busu.colors.cardBorder, label = "outline")
    val outlineWidth by animateDpAsState(if (selected) 3.dp else 1.dp, label = "outlineWidth")
    val shape = RoundedCornerShape(DS.Radii.card)
    Column(
        modifier = modifier
            .semantics { this.selected = selected }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.RadioButton,
                onClick = onClick,
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(DS.Space.s),
    ) {
        Image(
            painter = painterResource(type.thumbnail(Busu.colors.isDark)),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1.4f)
                .clip(shape)
                .border(outlineWidth, outline, shape),
        )
        Text(
            text = stringResource(type.title),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) accent else MaterialTheme.colorScheme.onSurface,
        )
    }
}

private val MapType.title: Int
    get() = when (this) {
        MapType.SIMPLE -> R.string.map_type_simple
        MapType.TRAFFIC -> R.string.map_type_traffic
    }

/** The same drawn streets for every type, with traffic on the traffic one; light or dark with the app's own appearance. */
@DrawableRes
private fun MapType.thumbnail(dark: Boolean): Int = when (this) {
    MapType.SIMPLE -> if (dark) R.drawable.map_type_simple_dark else R.drawable.map_type_simple_light
    MapType.TRAFFIC -> if (dark) R.drawable.map_type_traffic_dark else R.drawable.map_type_traffic_light
}
