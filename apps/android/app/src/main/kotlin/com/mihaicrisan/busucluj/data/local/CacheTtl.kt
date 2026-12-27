package com.mihaicrisan.busucluj.data.local

/** Cache lifetimes, the same as on iOS (SyncManager, StopCache). */
object CacheTtl {
    const val ROUTES_MS = 2 * 60 * 1000L

    /** Shapes are GTFS-stable; refetch after this long so a reshaped route can't
     *  show a stale polyline forever. */
    const val SHAPES_MS = 30L * 24 * 60 * 60 * 1000

    /** The station list: a stop added, moved or renamed shows within a day. */
    const val STOPS_MS = 24 * 60 * 60 * 1000L

    /** The list lacks a station someone opened, so it's out of date sooner. */
    const val STOPS_MISSING_ONE_MS = 60 * 60 * 1000L

    /** A time ahead of [now] was stamped by a clock since corrected: not fresh. */
    fun isFresh(cachedAt: Long, now: Long, ttlMs: Long): Boolean = now - cachedAt in 0 until ttlMs
}

/**
 * True only when every shape is cached AND younger than the TTL — a stale entry
 * triggers a refetch, which re-caches and bumps `downloadedAt`.
 */
fun allShapesFresh(downloadedAt: Map<String, Long>, shapeIds: List<String>, now: Long): Boolean =
    shapeIds.all { id ->
        downloadedAt[id]?.let { CacheTtl.isFresh(it, now, CacheTtl.SHAPES_MS) } == true
    }
