package com.mihaicrisan.busucluj.feature.schedules

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import com.mihaicrisan.busucluj.data.convex.dto.ConnectingRoute
import com.mihaicrisan.busucluj.data.local.LocalRoute
import com.mihaicrisan.busucluj.design.Busu
import com.mihaicrisan.busucluj.design.TransitMode

/** GTFS route types as Tranzy publishes them for Cluj. */
fun transitMode(routeType: Int): TransitMode = when (routeType) {
    0 -> TransitMode.TRAM
    11 -> TransitMode.TROLLEYBUS
    else -> TransitMode.BUS
}

val LocalRoute.mode: TransitMode get() = transitMode(routeType)

val ConnectingRoute.mode: TransitMode get() = transitMode(routeType)

@Composable
@ReadOnlyComposable
fun LocalRoute.color(): Color = Busu.colors.forLine(mode, shortName)

@Composable
@ReadOnlyComposable
fun ConnectingRoute.color(): Color = Busu.colors.forLine(mode, routeShortName)
