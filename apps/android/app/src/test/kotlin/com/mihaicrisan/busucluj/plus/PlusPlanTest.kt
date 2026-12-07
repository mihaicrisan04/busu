package com.mihaicrisan.busucluj.plus

import org.junit.Assert.assertEquals
import org.junit.Test

class PlusPlanTest {
    @Test
    fun `a Play subscription reads its base plan`() {
        assertEquals(PlusPlan.YEARLY, PlusPlan.of(productId = "plus", basePlan = "yearly", expires = true))
        assertEquals(PlusPlan.MONTHLY, PlusPlan.of(productId = "plus", basePlan = "monthly", expires = true))
    }

    @Test
    fun `without a base plan the product id names it`() {
        assertEquals(PlusPlan.YEARLY, PlusPlan.of(productId = "plus:yearly", basePlan = null, expires = true))
        assertEquals(PlusPlan.MONTHLY, PlusPlan.of(productId = "plus:monthly", basePlan = null, expires = true))
    }

    @Test
    fun `no end is lifetime`() {
        assertEquals(PlusPlan.LIFETIME, PlusPlan.of(productId = "lifetime", basePlan = null, expires = false))
    }
}
