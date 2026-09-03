package com.mihaicrisan.busucluj.feature.map.sheet

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mihaicrisan.busucluj.R
import com.mihaicrisan.busucluj.data.convex.dto.PlainSchedule
import com.mihaicrisan.busucluj.data.model.ServiceDay
import com.mihaicrisan.busucluj.design.Busu
import com.mihaicrisan.busucluj.design.BusuTheme
import com.mihaicrisan.busucluj.design.DS
import com.mihaicrisan.busucluj.design.LeadInSubtitle
import com.mihaicrisan.busucluj.design.Nunito

/**
 * The hero block of a route view: "Departs from ⟨origin⟩ in" over the next three
 * scheduled departures as countdown tiles. A live bus has already departed, so the
 * host leaves this section out for a tapped vehicle.
 */
internal fun LazyListScope.nextDeparturesSection(
    schedule: List<PlainSchedule>,
    directionId: Int,
    originStopName: String?,
    color: Color,
) {
    val departures = schedule.forDay(ServiceDay.current())?.departures(directionId).orEmpty()
    if (departures.isEmpty()) return
    item(key = "next-departures") {
        Column(verticalArrangement = Arrangement.spacedBy(DS.Space.s)) {
            if (originStopName != null) {
                LeadInSubtitle {
                    Text(stringResource(R.string.sheet_departs_from))
                    Text(
                        text = originStopName,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(stringResource(R.string.sheet_departs_in))
                }
            }
            val now = rememberMinuteOfDay()
            val upcoming = departures.filter { it.minutesOfDay >= now }.take(3)
            Row(horizontalArrangement = Arrangement.spacedBy(DS.Space.m)) {
                if (upcoming.isEmpty()) {
                    DepartureCard(minutes = null, highlighted = true, color = color)
                } else {
                    upcoming.forEachIndexed { index, departure ->
                        DepartureCard(
                            minutes = departure.minutesOfDay - now,
                            highlighted = index == 0,
                            color = color,
                        )
                    }
                }
            }
        }
    }
}

/**
 * One countdown tile — minutes until departure on a flat route-coloured fill. The
 * next departure is at full strength, the ones after it are dimmed.
 */
@Composable
private fun RowScope.DepartureCard(minutes: Int?, highlighted: Boolean, color: Color) {
    val parts = minutes?.let { countdownParts(it) }
    val onColor = MaterialTheme.colorScheme.onPrimary
    Column(
        modifier = Modifier
            .weight(1f)
            .background(
                color = if (highlighted) color else color.copy(alpha = 0.55f),
                shape = RoundedCornerShape(DS.Radii.card),
            )
            .padding(vertical = DS.Space.card),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        RollingNumber(minutes ?: -1) {
            Text(
                text = if (it < 0) "—" else parts?.value.orEmpty(),
                color = onColor,
                fontFamily = Nunito,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 32.sp,
            )
        }
        // kept in place (only faded out) when the value carries its own unit, so
        // the three tiles stay the same height
        Text(
            text = parts?.unit ?: stringResource(R.string.sheet_minutes),
            modifier = Modifier.alpha(if (parts?.unit != null) 1f else 0f),
            color = onColor,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            text = stringResource(
                if (minutes == null) R.string.sheet_none_today else R.string.sheet_scheduled,
            ),
            modifier = Modifier
                .padding(top = 3.dp)
                .background(onColor.copy(alpha = 0.22f), CircleShape)
                .padding(horizontal = 7.dp, vertical = 3.dp),
            color = onColor,
            fontFamily = Nunito,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 9.sp,
            textAlign = TextAlign.Center,
        )
    }
}

@PreviewLightDark
@Composable
private fun NextDeparturesPreview() {
    BusuTheme {
        val color = Busu.colors.trolleybus
        LazyColumn(modifier = Modifier.background(Busu.colors.screen).padding(DS.Space.l)) {
            nextDeparturesSection(
                schedule = previewSchedule,
                directionId = 0,
                originStopName = "Piața Unirii",
                color = color,
            )
        }
    }
}
