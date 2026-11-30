package com.mihaicrisan.busucluj.live

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mihaicrisan.busucluj.R
import com.mihaicrisan.busucluj.design.Busu
import com.mihaicrisan.busucluj.design.DS

/** The preview's background shape, for a shadow drawn under it. */
internal val LiveNotificationShape = RoundedCornerShape(24.dp)

/** Busu's ongoing notification as the shade shows it, expanded: header, title, rows or progress, one action. Decorative. */
@Composable
fun LiveNotificationPreview(content: LiveContent, action: String, width: Dp, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = modifier
            .width(width)
            .clearAndSetSemantics {}
            .background(Busu.colors.cardInterior.copy(alpha = 0.95f), LiveNotificationShape)
            .padding(start = DS.Space.l, end = DS.Space.l, top = DS.Space.m, bottom = 6.dp),
        verticalArrangement = Arrangement.spacedBy(DS.Space.xs),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(DS.Space.s), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(24.dp).background(colors.primary, CircleShape), contentAlignment = Alignment.Center) {
                Icon(painterResource(R.drawable.ic_busu_monochrome), null, tint = colors.onPrimary, modifier = Modifier.size(16.dp))
            }
            val header = listOfNotNull(stringResource(R.string.notification_preview_app), content.updated).joinToString(" · ")
            Text(header, style = SystemType.header, color = colors.onSurfaceVariant, maxLines = 1, modifier = Modifier.weight(1f))
            Icon(painterResource(R.drawable.ic_sheet_chevron_down), null, tint = colors.onSurfaceVariant, modifier = Modifier.size(20.dp))
        }
        Column(Modifier.padding(start = 32.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(content.title, style = SystemType.title, color = colors.onSurface, maxLines = 1)
            val progress = content.progress
            if (progress == null) {
                content.rows.forEach { Text(it, style = SystemType.body, color = colors.onSurfaceVariant, maxLines = 1) }
            } else {
                Text(content.text, style = SystemType.body, color = colors.onSurfaceVariant, maxLines = 1)
                ProgressTrack(progress.done.toFloat() / progress.total, Modifier.padding(top = DS.Space.s))
            }
        }
        Text(
            action,
            style = SystemType.action,
            color = colors.primary,
            modifier = Modifier.padding(start = DS.Space.xl).padding(horizontal = DS.Space.s, vertical = 6.dp),
        )
    }
}

/** The bus layout's track: [fraction] filled, the bus riding at the fill's end. */
@Composable
private fun ProgressTrack(fraction: Float, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    BoxWithConstraints(modifier.fillMaxWidth().height(BusSize), contentAlignment = Alignment.CenterStart) {
        Box(Modifier.fillMaxWidth().height(6.dp).background(colors.surfaceVariant, RoundedCornerShape(3.dp)))
        Box(Modifier.fillMaxWidth(fraction).height(6.dp).background(colors.primary, RoundedCornerShape(3.dp)))
        Box(
            Modifier
                .offset(x = (maxWidth * fraction - BusSize / 2).coerceIn(0.dp, maxWidth - BusSize))
                .size(BusSize)
                .background(colors.primary, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(painterResource(R.drawable.ic_mode_bus), null, tint = colors.onPrimary, modifier = Modifier.size(14.dp))
        }
    }
}

private val BusSize = 24.dp

/** Notifications are set in the system's type, not the app's. */
private object SystemType {
    val header = TextStyle(fontFamily = FontFamily.Default, fontSize = 12.sp, lineHeight = 16.sp)
    val title = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.Medium, fontSize = 16.sp, lineHeight = 22.sp)
    val body = TextStyle(fontFamily = FontFamily.Default, fontSize = 14.sp, lineHeight = 20.sp)
    val action = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 20.sp)
}
