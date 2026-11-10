package com.mihaicrisan.busucluj.feature.search

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mihaicrisan.busucluj.R
import com.mihaicrisan.busucluj.design.Busu
import com.mihaicrisan.busucluj.design.BusuTheme
import com.mihaicrisan.busucluj.design.DS
import com.mihaicrisan.busucluj.design.Nunito
import com.mihaicrisan.busucluj.feature.schedules.BusuIcons

private val KeyHeight = 52.dp
private val KeyGap = 8.dp

/**
 * Phone-style keypad for dialing a line: bare glyphs on the page, with the ripple
 * as the press state. Digits in a 3-wide grid; the non-digit prefixes Cluj uses
 * (B, M, N, P, S) share one full-width row above. One tick of haptic feedback per
 * press. The bottom-left chevron tucks the pad away — the accessible counterpart
 * to scroll-to-hide.
 */
@Composable
fun DialPad(
    letterKeys: List<String>,
    onKey: (String) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(KeyGap)) {
        if (letterKeys.isNotEmpty()) {
            DialRow {
                letterKeys.forEach { key ->
                    DialKey(label = key, modifier = Modifier.weight(1f)) { onKey(key) }
                }
            }
        }
        for (row in 0 until 3) {
            DialRow {
                for (column in 1..3) {
                    val digit = (row * 3 + column).toString()
                    DialKey(label = digit, modifier = Modifier.weight(1f)) { onKey(digit) }
                }
            }
        }
        DialRow {
            DialKey(
                icon = BusuIcons.ChevronDown,
                contentDescription = stringResource(R.string.dial_pad_hide),
                modifier = Modifier.weight(1f),
                onClick = onDismiss,
            )
            DialKey(label = "0", modifier = Modifier.weight(1f)) { onKey("0") }
            DialKey(
                icon = BusuIcons.Backspace,
                contentDescription = stringResource(R.string.dial_pad_delete),
                modifier = Modifier.weight(1f),
                onClick = onDelete,
            )
        }
    }
}

@Composable
private fun DialRow(content: @Composable RowScope.() -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(KeyGap),
        content = content,
    )
}

@Composable
private fun DialKey(
    modifier: Modifier = Modifier,
    label: String? = null,
    icon: ImageVector? = null,
    contentDescription: String? = null,
    onClick: () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    Box(
        modifier = modifier
            .then(if (label != null) Modifier.testTag("search_key_$label") else Modifier)
            .height(KeyHeight)
            .clip(RoundedCornerShape(DS.Radii.badge))
            .clickable {
                haptics.performHapticFeedback(HapticFeedbackType.KeyboardTap)
                onClick()
            },
        contentAlignment = Alignment.Center,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            Text(
                text = label.orEmpty(),
                fontFamily = Nunito,
                fontWeight = FontWeight.Medium,
                fontSize = 26.sp,
            )
        }
    }
}

@PreviewLightDark
@Composable
private fun DialPadPreview() {
    BusuTheme {
        Box(Modifier.background(Busu.colors.cardInterior).padding(DS.Space.l)) {
            DialPad(letterKeys = listOf("B", "M", "N", "P", "S"), onKey = {}, onDelete = {}, onDismiss = {})
        }
    }
}
