import CoreLocation
import Foundation

/// A station on foot from the phone: the straight-line distance at a walking
/// pace of about 80 m a minute, rounded up.
struct Walk: Equatable {
    let meters: CLLocationDistance

    init(from origin: CLLocation, to stop: PlainStop) {
        meters = origin.distance(from: CLLocation(latitude: stop.stopLat, longitude: stop.stopLon))
    }

    var minutes: Int {
        max(Int((meters / 80).rounded(.up)), 1)
    }

    /// The longest first, for the room there is: "2 min walk · 140 m", then
    /// "2 min walk". A kilometre and more is a ride away: "1.2 km".
    var descriptions: [String] {
        isWalk ? ["\(walkText) · \(distance)", walkText] : [distance]
    }

    var short: String {
        isWalk ? walkText : distance
    }

    private var isWalk: Bool {
        meters < 1000
    }

    private var walkText: String {
        String(localized: "\(minutes) min walk")
    }

    private var distance: String {
        let measurement = isWalk
            ? Measurement(value: (meters / 10).rounded() * 10, unit: UnitLength.meters)
            : Measurement(value: meters / 1000, unit: UnitLength.kilometers)
        return measurement.formatted(.measurement(
            width: .abbreviated,
            usage: .asProvided,
            numberFormatStyle: .number.precision(.fractionLength(isWalk ? 0 : 1))
        ))
    }
}
