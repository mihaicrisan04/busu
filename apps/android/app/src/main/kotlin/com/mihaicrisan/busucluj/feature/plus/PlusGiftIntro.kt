package com.mihaicrisan.busucluj.feature.plus

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import com.mihaicrisan.busucluj.R
import com.mihaicrisan.busucluj.design.DS
import com.mihaicrisan.busucluj.design.reveal
import java.time.Instant

/**
 * "Free until 8 March", "Busu+ is already on" and [message] under it, centred.
 * The chip's date is [lastDay], the gift's last day, in Cluj's time. Entrance plays once when [shown] turns true.
 */
@Composable
fun PlusGiftIntro(
    lastDay: Instant,
    message: String,
    modifier: Modifier = Modifier,
    shown: Boolean = true,
    titleStyle: TextStyle = MaterialTheme.typography.displaySmall,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(DS.Space.m),
    ) {
        PlusBadge(
            stringResource(R.string.plus_status_gift, dayText(lastDay)),
            modifier = Modifier.reveal(shown, delayMillis = 0),
            icon = PlusIcons.Gift,
            large = true,
        )
        Text(
            stringResource(R.string.gift_title),
            style = titleStyle,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
            modifier = Modifier.reveal(shown, delayMillis = 80).semantics { heading() },
        )
        Text(
            message,
            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.reveal(shown, delayMillis = 160),
        )
    }
}
