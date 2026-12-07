package com.mihaicrisan.busucluj.data

import com.mihaicrisan.busucluj.data.model.Coordinate
import java.math.BigDecimal
import java.time.ZoneId

/** Facts about the city Busu runs in. Twin of iOS `City`. */
object City {
    /** Cluj's clock: timetables, midnight, the Busu+ gift's end. */
    val zone: ZoneId = ZoneId.of("Europe/Bucharest")

    /** When buses run, in service-day minutes on Cluj's clock: 04:30 to 00:30 the night after, as `serviceHours` in convex/city.ts. */
    val serviceHours: IntRange = (4 * 60 + 30) until (24 * 60 + 30)

    /** Where the map opens before it knows where you are. */
    val center = Coordinate(latitude = 46.7712, longitude = 23.6236)

    /** A rough box around the city: launch only centres on you inside it. */
    val latitudes = 46.70..46.84
    val longitudes = 23.52..23.75

    /** CTP's SMS ticketing: text the line number here. */
    const val SMS_TICKET_NUMBER = "7479"

    /** The ticketing app, 24pay, and its Play page when it isn't installed. */
    const val TICKET_APP_PACKAGE = "com.twentyfourpay"
    const val TICKET_APP_STORE_URL = "https://play.google.com/store/apps/details?id=$TICKET_APP_PACKAGE"

    /** One CTP urban ticket, in lei. */
    val ticketPrice = BigDecimal("3.50")

    /** The local currency, and the name people call it by instead of "RON". */
    const val CURRENCY_CODE = "RON"
    const val CURRENCY_NAME = "lei"
}
