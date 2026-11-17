package com.mihaicrisan.busucluj.data

import java.math.BigDecimal

/** Facts about the city Busu runs in. Twin of iOS `City`. */
object City {
    /** One CTP urban ticket, in lei. */
    val ticketPrice = BigDecimal("3.50")

    /** The local currency, and the name people call it by instead of "RON". */
    const val CURRENCY_CODE = "RON"
    const val CURRENCY_NAME = "lei"
}
