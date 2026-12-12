@testable import Busu
import Foundation
import Testing

/// A station's "Open in Google Maps" pins its coordinates, and hides until it has them.
struct GoogleMapsLinkTests {
    private func stop(lat: Double, lon: Double) -> PlainStop {
        PlainStop(
            _id: "", stopId: 7, stopName: "Memorandumului", stopDesc: nil,
            stopLat: lat, stopLon: lon, locationType: nil, stopCode: nil
        )
    }

    @Test func pinsTheStopsCoordinates() {
        let url = stop(lat: 46.770439, lon: 23.591423).googleMapsURL
        #expect(url?.absoluteString == "https://www.google.com/maps/search/?api=1&query=46.770439,23.591423")
    }

    @Test func noLinkForAnUnlocatedStop() {
        #expect(stop(lat: 0, lon: 0).googleMapsURL == nil)
    }
}
