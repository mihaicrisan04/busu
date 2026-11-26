package com.mihaicrisan.busucluj.data

import java.math.BigDecimal
import java.time.ZoneId

/** Facts about the city Busu runs in. Twin of iOS `City`. */
object City {
    /** Cluj's clock: timetables, midnight, the Busu+ gift's end. */
    val zone: ZoneId = ZoneId.of("Europe/Bucharest")

    /** One CTP urban ticket, in lei. */
    val ticketPrice = BigDecimal("3.50")

    /** The local currency, and the name people call it by instead of "RON". */
    const val CURRENCY_CODE = "RON"
    const val CURRENCY_NAME = "lei"
}
