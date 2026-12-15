package com.mihaicrisan.busucluj.feature.whatsnew

import com.mihaicrisan.busucluj.data.convex.dto.PlainStopWithTime
import com.mihaicrisan.busucluj.data.convex.dto.Vehicle
import com.mihaicrisan.busucluj.data.model.Coordinate
import com.mihaicrisan.busucluj.data.model.Departure
import com.mihaicrisan.busucluj.data.model.ServiceDay
import com.mihaicrisan.busucluj.data.model.StationLine
import com.mihaicrisan.busucluj.design.TransitMode
import com.mihaicrisan.busucluj.design.routeType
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

    /** Line 25, a trolleybus: the line every graphic shows. */
    const val line25 = "25"
    val line25Mode = TransitMode.TROLLEYBUS
    const val line25RouteId = 14

    /** Line 25 from Disp. Clăbucet, its stops as the backend sends them. Twin of iOS `line25Stops`. */

    val line25Stops: List<PlainStopWithTime> = listOf(
        Triple(1, "Disp. Clăbucet", 46.75144 to 23.54292), Triple(2, "Primăverii", 46.75181 to 23.54553),
        Triple(3, "Minerva", 46.7543 to 23.5541), Triple(4, "Izlazului", 46.755388 to 23.561951),
        Triple(5, "Calea Mănăștur", 46.760746 to 23.564436), Triple(6, "Agronomia", 46.762585 to 23.571361),
        Triple(7, "Calea Moților", 46.766114 to 23.579605), Triple(8, "Memorandumului Sud", 46.769625 to 23.58712),
        Triple(9, "Victoria", 46.77166 to 23.59278), Triple(10, "Regionala CFR", 46.772974 to 23.596942),
        Triple(168, "Biserica Sf. Petru", 46.776237 to 23.606287), Triple(169, "P-ța Mărăști", 46.777569 to 23.611278),
        Triple(170, "Mareșal C-tin Prezan", 46.778392 to 23.615791), Triple(171, "Dorobanților", 46.77788 to 23.61995),
        Triple(172, "Campus Universitar Vest", 46.774108 to 23.621661), Triple(173, "Iulius Mall Vest", 46.771454 to 23.625208),
        Triple(174, "Valeriu Bologa", 46.769819 to 23.628204), Triple(178, "Snagov Nord", 46.767956 to 23.628429),
    ).mapIndexed { index, (id, name, position) ->
        PlainStopWithTime(id = "sample-$id", stopId = id, stopName = name, stopLat = position.first, stopLon = position.second, sequence = index)
    }

    /** The stop the bus has just left, Izlazului: the stops ahead of it start after it. */
    private const val LINE25_BUS_LEG = 3

    /** One of its trolleybuses halfway past Izlazului, then at Calea Mănăștur on the beat. */
    fun line25Bus(beat: Boolean): Vehicle {
        val from = line25Stops[LINE25_BUS_LEG]
        val to = line25Stops[LINE25_BUS_LEG + 1]
        val along = if (beat) 1.0 else 0.5
        return line25Vehicle(
            Coordinate(from.stopLat + (to.stopLat - from.stopLat) * along, from.stopLon + (to.stopLon - from.stopLon) * along),
        )
    }

    /** Minutes until that bus reaches each stop ahead, one fewer on the beat. */
    fun line25StopMinutes(beat: Boolean): Map<Int, Int> {
        val minutes = listOf(1, 3, 5, 8, 10, 12, 15, 17, 19, 21, 23, 25, 27, 29)
        return line25Stops.drop(LINE25_BUS_LEG + 1).map { it.stopId }.zip(minutes.map { (it - if (beat) 1 else 0).coerceAtLeast(0) }).toMap()
    }

    /** Its shape along Memorandumului, from Calea Moților on to Victoria. */
    val memorandumuluiShape: List<Coordinate> = listOf(
        46.76616 to 23.57953, 46.76617 to 23.57956, 46.76622 to 23.57969, 46.76635 to 23.58006, 46.76644 to 23.58027,
        46.7666 to 23.58065, 46.76673 to 23.58094, 46.76679 to 23.58107, 46.76684 to 23.58119, 46.76687 to 23.58127,
        46.76696 to 23.58143, 46.76723 to 23.58199, 46.76732 to 23.58217, 46.76737 to 23.58226, 46.76761 to 23.58275,
        46.76763 to 23.58279, 46.76784 to 23.58322, 46.7679 to 23.58334, 46.76797 to 23.58347, 46.76828 to 23.58405,
        46.7683 to 23.5841, 46.76861 to 23.58469, 46.76864 to 23.58476, 46.76869 to 23.58485, 46.76873 to 23.58493,
        46.76876 to 23.58499, 46.76897 to 23.58544, 46.76899 to 23.5855, 46.76903 to 23.58557, 46.7692 to 23.58596,
        46.76937 to 23.58636, 46.76951 to 23.58671, 46.76959 to 23.5869, 46.76966 to 23.58708, 46.76977 to 23.58734,
        46.76978 to 23.58737, 46.77018 to 23.58831, 46.77021 to 23.58838, 46.77025 to 23.58848, 46.77068 to 23.58943,
        46.77076 to 23.5896, 46.77078 to 23.58963, 46.7708 to 23.58969, 46.77088 to 23.58982, 46.771 to 23.59002,
        46.77106 to 23.59016, 46.77109 to 23.59023, 46.77118 to 23.59051, 46.77139 to 23.59123, 46.77142 to 23.59134,
        46.77144 to 23.59141, 46.7715 to 23.59162, 46.77178 to 23.5926,
    ).map { (latitude, longitude) -> Coordinate(latitude, longitude) }

    /** Where on that shape the selected bus is: 5 minutes from Memorandumului Sud, then 4. */
    const val memorandumuluiSplit = 21
    val memorandumuluiBus = line25Vehicle(memorandumuluiShape[memorandumuluiSplit])
    val memorandumuluiStop = line25Stops[7]

    fun memorandumuluiMinutes(beat: Boolean) = if (beat) 4 else 5

    /** The selected bus's position, this many seconds old. */
    const val positionAge = 8

    /**
     * For the traffic map: Calea Dorobanților at Aurel Vlaicu, among the centre's busiest roads, where Mapbox's
     * thinner traffic data for Cluj still shows. iOS centres by Piața Mihai Viteazu, where Apple's has plenty.
     */
    val trafficCoordinate = Coordinate(latitude = 46.7783, longitude = 23.6172)

    private fun line25Vehicle(at: Coordinate) = Vehicle(
        id = "sample-25",
        latitude = at.latitude,
        longitude = at.longitude,
        routeId = line25RouteId,
        routeShortName = line25,
        routeType = line25Mode.routeType,
    )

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
