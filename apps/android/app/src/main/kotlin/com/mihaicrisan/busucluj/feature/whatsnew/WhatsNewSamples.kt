package com.mihaicrisan.busucluj.feature.whatsnew

import com.mihaicrisan.busucluj.data.convex.dto.Vehicle
import com.mihaicrisan.busucluj.data.model.Coordinate
import com.mihaicrisan.busucluj.data.model.Departure
import com.mihaicrisan.busucluj.data.model.ServiceDay
import com.mihaicrisan.busucluj.data.model.StationLine
import com.mihaicrisan.busucluj.feature.map.sheet.TimetableDirection
import com.mihaicrisan.busucluj.station.StationTimes
import com.mihaicrisan.busucluj.widget.SampleLine
import com.mihaicrisan.busucluj.widget.StationWidgetSample
import com.mihaicrisan.busucluj.widget.WidgetSamples

/**
 * The What's New graphics' frozen data: Unirii at 9:41 in Cluj like every
 * in-app widget graphic, its 25 coming in 4 minutes before each graphic's
 * one beat and in 3 after it. Twin of iOS `WhatsNewSamples`.
 */
internal object WhatsNewSamples {
    /** The Station widget and the watched station's notification: [WidgetSamples.unirii], the 25 a minute further out before the beat. */
    fun unirii(beat: Boolean): StationWidgetSample {
        val sample = WidgetSamples.unirii()
        if (beat) return sample
        val first = sample.rows.first()
        val due = sample.updatedAt.plusSeconds(4 * 60)
        return sample.copy(rows = listOf(first.copy(time = StationTimes.Time.Minutes(4, due))) + sample.rows.drop(1))
    }

    /** Unirii's sheet: the 25 to Clăbucet in 4 minutes, then 3, and the 35 to Zorilor in 7, both live. */
    fun stationLines(beat: Boolean): List<StationLine> = WidgetSamples.stationLines(lines(beat))

    /** The Unirii stop on 24 and 24B, the one the graphic's map is centred on. */
    val stationCoordinate = Coordinate(latitude = 46.76896, longitude = 23.62968)

    /** The buses on their way to Unirii, as the map draws them. */
    val vehicles: List<Vehicle> = lines(beat = true).map(::vehicle)

    /** Line 25 from Clăbucet to Bucium, opened from one of its buses: the one direction a live bus's sheet shows. */
    val timetableDirection = TimetableDirection(id = 0, origin = "Clăbucet", destination = "Bucium")

    /** [WidgetSamples.line25] on a weekday: every 6 minutes from 05:02, so … 09:38, 09:44, 09:50, 09:56 … */
    val timetableDepartures: List<Departure> = WidgetSamples.line25.terminals.first().departures(ServiceDay.WEEKDAY)

    /** 9:41, then 9:45 on the beat: the 09:44 has left and the drum rolls on to the 09:50. */
    fun timetableNow(beat: Boolean): Int = 9 * 60 + if (beat) 45 else 41

    /** By A. Vlaicu, where no street label crosses the band of map above the timetable's sheet and its credit. */
    val timetableMapCenter = Coordinate(latitude = 46.7805, longitude = 23.627826)

    private fun lines(beat: Boolean) = listOf(
        SampleLine("25", "Disp. Clăbucet", listOf(if (beat) 3 else 4, 13), routeId = 25),
        SampleLine("35", "Zorilor", listOf(7, 17), routeId = 35),
    )

    private fun vehicle(line: SampleLine) = Vehicle(
        id = "sample-${line.line}",
        latitude = stationCoordinate.latitude,
        longitude = stationCoordinate.longitude,
        routeId = line.routeId,
        routeShortName = line.line,
        routeType = WidgetSamples.BUS,
    )
}
