package com.mihaicrisan.busucluj.data.convex.dto

import com.mihaicrisan.busucluj.data.convex.ConvexInt
import kotlinx.serialization.Serializable

/** The minutes until a bus reaches one of the stops still ahead of it, from `queries:busStopEtas`: the number `queries:stopArrivals` gives that stop. */
@Serializable
data class BusStopEta(
    @Serializable(with = ConvexInt::class) val stopId: Int,
    @Serializable(with = ConvexInt::class) val etaMinutes: Int,
)
