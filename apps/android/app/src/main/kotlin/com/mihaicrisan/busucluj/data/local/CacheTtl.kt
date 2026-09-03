package com.mihaicrisan.busucluj.data.local

/** Cache lifetimes, ported 1:1 from the iOS SyncManager. */
object CacheTtl {
    const val ROUTES_MS = 2 * 60 * 1000L

    /** Shapes are GTFS-stable; refetch after this long so a reshaped route can't
     *  show a stale polyline forever. */
    const val SHAPES_MS = 30L * 24 * 60 * 60 * 1000

    /** CTP timetables change seasonally; a week-stale cache is fine and avoids
     *  re-scraping every time a route is opened. */
    const val SCHEDULES_MS = 7L * 24 * 60 * 60 * 1000

    fun isFresh(cachedAt: Long, now: Long, ttlMs: Long): Boolean = now - cachedAt < ttlMs
}

/**
 * True only when every shape is cached AND younger than the TTL — a stale entry
 * triggers a refetch, which re-caches and bumps `downloadedAt`.
 */
fun allShapesFresh(downloadedAt: Map<String, Long>, shapeIds: List<String>, now: Long): Boolean =
    shapeIds.all { id ->
        downloadedAt[id]?.let { CacheTtl.isFresh(it, now, CacheTtl.SHAPES_MS) } == true
    }
