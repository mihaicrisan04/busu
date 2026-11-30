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

    /// Line 25 opened from one of its trolleybuses, on its way to Bucium.
    static let timetableLine = "25"
    static let timetableMode = TransitMode.trolleybus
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
}
