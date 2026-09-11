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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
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

/** Compact keys keep the pad one-thumb friendly while leaving the results room. */
private val KeyHeight = 46.dp
private val LetterKeyWidth = 52.dp
private val KeyGap = 8.dp

/**
 * Phone-style keypad for dialing a line. Digits in a 3-wide grid; the non-digit
 * prefixes Cluj uses (B, M, N, P, S) sit centered above. One tick of haptic
 * feedback per press. The bottom-left chevron tucks the pad away — the
 * accessible counterpart to scroll-to-hide.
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
            Row(
                modifier = Modifier.align(Alignment.CenterHorizontally),
                horizontalArrangement = Arrangement.spacedBy(KeyGap),
            ) {
                letterKeys.forEach { key ->
                    DialKey(label = key, modifier = Modifier.width(LetterKeyWidth)) { onKey(key) }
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
            .height(KeyHeight)
            .clip(RoundedCornerShape(DS.Radii.badge))
            // the keypad's own background in every theme: they coincide in light,
            // and this keeps dark just as clean instead of standing out
            .background(Busu.colors.screen)
            .clickable {
                haptics.performHapticFeedback(HapticFeedbackType.KeyboardTap)
                onClick()
            },
        contentAlignment = Alignment.Center,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription, Modifier.size(24.dp))
        } else {
            Text(
                text = label.orEmpty(),
                fontFamily = Nunito,
                fontWeight = FontWeight.Medium,
                fontSize = 22.sp,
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
