import CoreLocation
import SwiftUI

/// The What's New graphics' frozen data: 9:41 in Cluj like every in-app widget
/// graphic, the numbers before and after each graphic's one beat.
enum WhatsNewSamples {
    /// The station widget: Unirii, its 25 coming in 4 minutes, then 3.
    static func station(beat: Bool) -> StationWidgetSample {
        var sample = StationWidgetSample.unirii
        sample.rows[0] = sample.rows[0].due(in: beat ? 3 : 4)
        return sample
    }

    /// The followed bus on the Lock Screen: the 8, 2 minutes out, then 1.
    static func followWhen(beat: Bool) -> StationCountdown.When {
        .minutes(beat ? 1 : 2)
    }

    /// Its Live Activity's state; `followWhen` stands in for the minutes.
    static var followState: FollowAttributes.ContentState {
        .init(
            arrivesAt: UnixTime(WidgetSamples.now.addingTimeInterval(2 * 60)), atStation: false,
            updatedAt: UnixTime(WidgetSamples.now)
        )
    }

    static var follow: FollowAttributes {
        FollowAttributes(
            line: "8", routeType: TransitMode.trolleybus.rawValue, tone: BrandTheme.shared.tone, headsign: "P-ța M. Viteazul Sud", stopId: 0,
            stopName: "A. Vlaicu", vehicleId: "0", startedAt: WidgetSamples.now
        )
    }

    /// The Lock Screen's clock over the wallpaper: "9:41", like the real one.
    static let clock = WidgetSamples.lockScreenClock

    /// Lock Screen text.
    static let lockInk = Color.white
    static let lockInkSecondary = Color(hex: TransitPalette.darkHex(.soft, tone: .purple))
    /// The clock's frosted lilac, from the board's Lock Screen.
    static let lockGlass = Color(hex: TransitPalette.darkHex(.mid, tone: .purple))
    /// The circular widget's backing, tinted toward the wallpaper as the system does.
    static let lockCircle = LinearGradient(
        colors: [
            Color(hex: TransitPalette.lightHex(.mid, tone: .purple)),
            Color(hex: TransitPalette.lightHex(.soft, tone: .purple))
        ],
        startPoint: .leading, endPoint: .trailing
    )

    /// The open station on the map: A. Vlaicu (stop 225).
    static let stationCoordinate = CLLocationCoordinate2D(latitude: 46.780775, longitude: 23.627826)

    /// The 30 on its way to A. Vlaicu, as the live map draws it.
    static let vehicle: Vehicle? = {
        let json = #"""
        {"_id":"sample-30","label":null,"latitude":46.78085,"longitude":23.6269,"timestamp":null,"speed":null,
         "routeId":30,"tripId":null,"routeShortName":"30","routeColor":null,"routeType":3,
         "wheelchairAccessible":null,"bikeAccessible":null}
        """#
        return try? JSONDecoder().decode(Vehicle.self, from: Data(json.utf8))
    }()

    /// A. Vlaicu's sheet: the 5 due in a minute (then now), the 8 and the M41
    /// in a minute, the 12 in two.
    static func stationLines(beat: Bool) -> [StationLine] {
        [
            WidgetSamples.stationLine("5", .trolleybus, headsign: "P-ța Gării Sosire", minutes: beat ? 0 : 1, later: [16, 31]),
            WidgetSamples.stationLine("8", .trolleybus, headsign: "P-ța M. Viteazul Sud", minutes: 1, later: [24, 43]),
            WidgetSamples.stationLine("M41", headsign: "Arte Plastice", minutes: 1, later: [21, 41]),
            WidgetSamples.stationLine("12", .trolleybus, headsign: "ERS CUG Sud", minutes: 2, later: [19, 34])
        ]
    }

    /// Line 25, a trolleybus line, in every graphic that opens a line.
    static let line25 = SampleLine(shortName: "25", mode: .trolleybus, routeId: 14)

    /// Line 25 opened from one of its trolleybuses, on its way to Bucium.
    static let timetableDirection = TimetableDirection(id: 0, origin: "Clăbucet", destination: "Bucium")

    /// Its weekday drum at 9:41, resting on the 9:44; on the beat the 9:44
    /// has left and the 9:50 is next.
    static func timetableColumn(beat: Bool) -> DepartureDrums.Column {
        let departures = WidgetSamples.line25Clabucet.departures(on: .weekday)
        return DepartureDrums.Column(
            direction: timetableDirection,
            departures: departures,
            resting: TimetableAnchor.nowIndex(in: departures, now: timetableNow(beat: beat))
        )
    }

    /// Minutes after midnight: 9:41, then 9:45.
    static func timetableNow(beat: Bool) -> Int {
        beat ? 9 * 60 + 45 : 9 * 60 + 41
    }

    // MARK: - Line 25 on the move (1.4)

    /// Line 25 from Disp. Clăbucet, its stops as the backend sends them.
    static let line25Stops: [PlainStopWithTime] = line25StopRows.enumerated().map { index, stop in
        PlainStopWithTime(
            _id: "sample-\(stop.id)", stopId: stop.id, stopName: stop.name, stopDesc: nil, stopLat: stop.lat, stopLon: stop.lon,
            locationType: nil, stopCode: nil, arrivalTime: nil, sequence: index
        )
    }

    private static let line25StopRows: [(id: Int, name: String, lat: Double, lon: Double)] = [
        (1, "Disp. Clăbucet", 46.75144, 23.54292), (2, "Primăverii", 46.75181, 23.54553),
        (3, "Minerva", 46.7543, 23.5541), (4, "Izlazului", 46.755388, 23.561951),
        (5, "Calea Mănăștur", 46.760746, 23.564436), (6, "Agronomia", 46.762585, 23.571361),
        (7, "Calea Moților", 46.766114, 23.579605), (8, "Memorandumului Sud", 46.769625, 23.58712),
        (9, "Victoria", 46.77166, 23.59278), (10, "Regionala CFR", 46.772974, 23.596942),
        (168, "Biserica Sf. Petru", 46.776237, 23.606287), (169, "P-ța Mărăști", 46.777569, 23.611278),
        (170, "Mareșal C-tin Prezan", 46.778392, 23.615791), (171, "Dorobanților", 46.77788, 23.61995),
        (172, "Campus Universitar Vest", 46.774108, 23.621661), (173, "Iulius Mall Vest", 46.771454, 23.625208),
        (174, "Valeriu Bologa", 46.769819, 23.628204), (178, "Snagov Nord", 46.767956, 23.628429)
    ]

    /// The stop the bus is headed to, Calea Mănăștur: the ones before it are behind it.
    static let line25NextStop = 4

    /// One of its trolleybuses past Izlazului, then at Calea Mănăștur.
    static func line25Bus(beat: Bool) -> Vehicle? {
        let from = line25Stops[line25NextStop - 1], to = line25Stops[line25NextStop]
        let along = beat ? 1 : 0.5
        return line25Vehicle(at: CLLocationCoordinate2D(
            latitude: from.stopLat + (to.stopLat - from.stopLat) * along,
            longitude: from.stopLon + (to.stopLon - from.stopLon) * along
        ))
    }

    /// Minutes until that bus reaches each stop ahead, one fewer on the beat.
    static func line25StopMinutes(beat: Bool) -> [Int: Int] {
        let minutes = [1, 3, 5, 8, 10, 12, 15, 17, 19, 21, 23, 25, 27, 29]
        return Dictionary(uniqueKeysWithValues: zip(line25Stops.dropFirst(line25NextStop).map(\.stopId), minutes.map { max($0 - (beat ? 1 : 0), 0) }))
    }

    /// Its shape along Memorandumului, from Calea Moților on to Victoria.
    static let memorandumuluiShape = memorandumuluiPoints.map { CLLocationCoordinate2D(latitude: $0.lat, longitude: $0.lon) }

    private static let memorandumuluiPoints: [(lat: Double, lon: Double)] = [
        (46.76616, 23.57953), (46.76617, 23.57956), (46.76622, 23.57969), (46.76635, 23.58006), (46.76644, 23.58027),
        (46.7666, 23.58065), (46.76673, 23.58094), (46.76679, 23.58107), (46.76684, 23.58119), (46.76687, 23.58127),
        (46.76696, 23.58143), (46.76723, 23.58199), (46.76732, 23.58217), (46.76737, 23.58226), (46.76761, 23.58275),
        (46.76763, 23.58279), (46.76784, 23.58322), (46.7679, 23.58334), (46.76797, 23.58347), (46.76828, 23.58405),
        (46.7683, 23.5841), (46.76861, 23.58469), (46.76864, 23.58476), (46.76869, 23.58485), (46.76873, 23.58493),
        (46.76876, 23.58499), (46.76897, 23.58544), (46.76899, 23.5855), (46.76903, 23.58557), (46.7692, 23.58596),
        (46.76937, 23.58636), (46.76951, 23.58671), (46.76959, 23.5869), (46.76966, 23.58708), (46.76977, 23.58734),
        (46.76978, 23.58737), (46.77018, 23.58831), (46.77021, 23.58838), (46.77025, 23.58848), (46.77068, 23.58943),
        (46.77076, 23.5896), (46.77078, 23.58963), (46.7708, 23.58969), (46.77088, 23.58982), (46.771, 23.59002),
        (46.77106, 23.59016), (46.77109, 23.59023), (46.77118, 23.59051), (46.77139, 23.59123), (46.77142, 23.59134),
        (46.77144, 23.59141), (46.7715, 23.59162), (46.77178, 23.5926)
    ]

    /// Where on that shape the selected bus is: 5 minutes from Memorandumului Sud, then 4.
    static let memorandumuluiSplit = 21
    static let memorandumuluiBus = line25Vehicle(at: memorandumuluiShape[memorandumuluiSplit])
    static var memorandumuluiStop: PlainStopWithTime {
        line25Stops[7]
    }

    static func memorandumuluiMinutes(beat: Bool) -> Int {
        beat ? 4 : 5
    }

    /// The selected bus's position, this many seconds old.
    static let positionAge = 8

    /// For the traffic map: Piața Mihai Viteazu by the Someș, where the
    /// centre's main roads meet.
    static let trafficCoordinate = CLLocationCoordinate2D(latitude: 46.7745, longitude: 23.5905)

    private static func line25Vehicle(at coordinate: CLLocationCoordinate2D) -> Vehicle? {
        let json = """
        {"_id":"sample-25","label":null,"latitude":\(coordinate.latitude),"longitude":\(coordinate.longitude),"timestamp":null,
         "speed":null,"routeId":\(line25.routeId),"tripId":null,"routeShortName":"\(line25.shortName)","routeColor":null,"routeType":\(line25.mode.rawValue),
         "wheelchairAccessible":null,"bikeAccessible":null}
        """
        return try? JSONDecoder().decode(Vehicle.self, from: Data(json.utf8))
    }
}

/// A line as the graphics show it: its number, its mode and its shade.
struct SampleLine {
    let shortName: String
    let mode: TransitMode
    let routeId: Int

    /// In today's tone (green on Fridays), like the route sheet's.
    var color: Color {
        Color.forLine(routeType: mode.rawValue, shortName: shortName)
    }
}
