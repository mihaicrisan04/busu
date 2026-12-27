package com.mihaicrisan.busucluj.data

import com.mihaicrisan.busucluj.data.local.CacheTtl
import com.mihaicrisan.busucluj.data.local.allShapesFresh
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CacheTtlTest {
    private val now = 1_800_000_000_000L

    @Test
    fun `entry younger than the ttl is fresh`() {
        assertTrue(CacheTtl.isFresh(now - CacheTtl.ROUTES_MS + 1, now, CacheTtl.ROUTES_MS))
    }

    @Test
    fun `entry exactly at the ttl is stale`() {
        assertFalse(CacheTtl.isFresh(now - CacheTtl.ROUTES_MS, now, CacheTtl.ROUTES_MS))
    }

    @Test
    fun `an entry stamped ahead of a corrected clock is stale`() {
        assertFalse(CacheTtl.isFresh(now + 1, now, CacheTtl.STOPS_MS))
    }

    @Test
    fun `shapes are fresh only when every id is cached and young`() {
        val fresh = now - 1000
        assertTrue(allShapesFresh(mapOf("a" to fresh, "b" to fresh), listOf("a", "b"), now))
    }

    @Test
    fun `a missing shape id makes the set stale`() {
        assertFalse(allShapesFresh(mapOf("a" to now), listOf("a", "b"), now))
    }

    @Test
    fun `one expired shape makes the set stale`() {
        val expired = now - CacheTtl.SHAPES_MS - 1
        assertFalse(allShapesFresh(mapOf("a" to now, "b" to expired), listOf("a", "b"), now))
    }

    @Test
    fun `an empty request is trivially fresh`() {
        assertTrue(allShapesFresh(emptyMap(), emptyList(), now))
    }

    @Test
    fun `ttls match the ios sync manager`() {
        assertTrue(CacheTtl.ROUTES_MS == 120_000L)
        assertTrue(CacheTtl.SHAPES_MS == 30L * 24 * 60 * 60 * 1000)
    }
}
