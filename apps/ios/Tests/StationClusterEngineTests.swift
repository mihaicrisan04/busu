import CoreLocation
import MapKit
import Testing
@testable import Busu

struct StationClusterEngineTests {
    private let engine = StationClusterEngine(soloBelowMetersPerPoint: 0.8)
    private let origin = CLLocationCoordinate2D(latitude: 46.7712, longitude: 23.6236)
    private let screenWidth = 393.0

    private func station(_ id: Int, east: Double = 0, north: Double = 0) -> PlainStop {
        let metersPerDegree = 111_320.0
        return PlainStop(
            _id: "\(id)",
            stopId: id,
            stopName: "Stop \(id)",
            stopDesc: nil,
            stopLat: origin.latitude + north / metersPerDegree,
            stopLon: origin.longitude + east / (metersPerDegree * cos(origin.latitude * .pi / 180)),
            locationType: nil,
            stopCode: nil
        )
    }

    /// Lays out `stations` on a phone-wide screen showing `metersAcross` of ground.
    private func ids(_ stations: [PlainStop], metersAcross: Double, selectedId: Int? = nil) -> [String] {
        let width = metersAcross * MKMapPointsPerMeterAtLatitude(origin.latitude)
        let center = MKMapPoint(origin)
        let rect = MKMapRect(x: center.x - width / 2, y: center.y - width, width: width, height: width * 2)
        return engine
            .items(for: stations, in: rect, zoomScale: screenWidth / width, keepingSolo: selectedId)
            .map(\.id)
    }

    @Test func aPairAcrossTheStreetMergesZoomedOut() {
        let pair = [station(1), station(2, east: 30)]
        #expect(ids(pair, metersAcross: 1000) == ["sc-1-2"])
    }

    @Test func everyStationStandsAlonePastTheCutOff() {
        let pair = [station(1), station(2, east: 30)]
        #expect(ids(pair, metersAcross: 300) == ["s-1", "s-2"])
    }

    @Test func stationsAStreetApartStaySeparate() {
        let apart = [station(1), station(2, east: 200)]
        #expect(ids(apart, metersAcross: 1000) == ["s-1", "s-2"])
    }

    @Test func theOpenStationNeverJoinsAGroup() {
        let pair = [station(1), station(2, east: 30)]
        #expect(ids(pair, metersAcross: 1000, selectedId: 2) == ["s-1", "s-2"])
    }
}
