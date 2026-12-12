import CoreLocation
import Foundation

/// A physical stop, from `actions:getAllStops` — the full reference list (~913),
/// used to draw the map's station layer. Static data, cached in memory for the
/// session.
struct PlainStop: Decodable, Identifiable, Equatable {
    let _id: String
    let stopId: Int
    let stopName: String
    let stopDesc: String?
    let stopLat: Double
    let stopLon: Double
    let locationType: Int?
    let stopCode: String?

    var id: Int {
        stopId
    }

    var coordinate: CLLocationCoordinate2D {
        CLLocationCoordinate2D(latitude: stopLat, longitude: stopLon)
    }

    static func == (lhs: PlainStop, rhs: PlainStop) -> Bool {
        lhs.stopId == rhs.stopId
    }
}

extension PlainStop: Hashable {
    func hash(into hasher: inout Hasher) {
        hasher.combine(stopId)
    }
}

extension PlainStop {
    /// A starred station's stop: the loaded one, or one made from what the
    /// favourite kept when the stop list hasn't loaded.
    init(favorite: FavoriteStation, in stops: [Int: PlainStop]) {
        if let stop = stops[favorite.stopId] {
            self = stop
        } else {
            self.init(
                _id: "",
                stopId: favorite.stopId,
                stopName: favorite.name,
                stopDesc: nil,
                stopLat: 0,
                stopLon: 0,
                locationType: nil,
                stopCode: nil
            )
        }
    }

    /// One of a line's stops, as the station it is.
    init(_ stop: PlainStopWithTime) {
        self.init(
            _id: stop._id,
            stopId: stop.stopId,
            stopName: stop.stopName,
            stopDesc: stop.stopDesc,
            stopLat: stop.stopLat,
            stopLon: stop.stopLon,
            locationType: stop.locationType,
            stopCode: stop.stopCode
        )
    }

    /// False for a starred station that arrived before the stops that locate it.
    var isLocated: Bool {
        stopLat != 0 || stopLon != 0
    }

    /// A pin on the stop in Google Maps: its app takes the link when installed,
    /// the browser otherwise.
    var googleMapsURL: URL? {
        guard isLocated else { return nil }
        var components = URLComponents(string: "https://www.google.com/maps/search/")
        components?.queryItems = [
            URLQueryItem(name: "api", value: "1"),
            URLQueryItem(name: "query", value: "\(stopLat),\(stopLon)")
        ]
        return components?.url
    }
}
