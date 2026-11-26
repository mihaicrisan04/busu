@testable import Busu
import Foundation
import MapKit
import Testing

/// A centred or fitted target sits mid-way up the strip a sheet leaves visible.
struct MapFramingTests {
    private let phone = CGSize(width: 402, height: 874)

    private func mercatorY(_ latitude: CLLocationDegrees) -> Double {
        log(tan(.pi / 4 + latitude * .pi / 360))
    }

    /// Where `target` lands on a map of `size` showing `region`, as a share of
    /// its height from the top. Like MapKit, the map scales so both spans fit.
    private func screenY(of target: CLLocationCoordinate2D, in region: MKCoordinateRegion, size: CGSize) -> Double {
        let top = mercatorY(region.center.latitude + region.span.latitudeDelta / 2)
        let bottom = mercatorY(region.center.latitude - region.span.latitudeDelta / 2)
        let pointsPerUnit = min(size.width / (region.span.longitudeDelta * .pi / 180), size.height / (top - bottom))
        return 0.5 + (mercatorY(region.center.latitude) - mercatorY(target.latitude)) * pointsPerUnit / size.height
    }

    @Test func centredStationSitsMidWayAboveHalfHeightSheet() {
        let station = CLLocationCoordinate2D(latitude: 46.7712, longitude: 23.6236)
        let region = MKCoordinateRegion.centered(
            on: station, span: 0.01, sheetCoverage: 0.5, heightPerWidth: phone.height / phone.width
        )
        #expect(abs(screenY(of: station, in: region, size: phone) - 0.25) < 0.005)
    }

    @Test func centredStationSitsMidWayAbovePeekingSheet() {
        let station = CLLocationCoordinate2D(latitude: 46.7712, longitude: 23.6236)
        let region = MKCoordinateRegion.centered(
            on: station, span: 0.01, sheetCoverage: 0.2, heightPerWidth: phone.height / phone.width
        )
        #expect(abs(screenY(of: station, in: region, size: phone) - 0.4) < 0.005)
    }

    @Test func fittedWideLineSitsMidWayAboveHalfHeightSheet() throws {
        let shape = [
            CLLocationCoordinate2D(latitude: 46.765, longitude: 23.55),
            CLLocationCoordinate2D(latitude: 46.775, longitude: 23.65),
        ]
        let region = try #require(MKCoordinateRegion.fitting(
            shape, sheetCoverage: 0.5, heightPerWidth: phone.height / phone.width
        ))
        let middle = CLLocationCoordinate2D(latitude: 46.77, longitude: 23.60)
        #expect(abs(screenY(of: middle, in: region, size: phone) - 0.25) < 0.005)
    }

    @Test func fittedTallLineStaysInsideTheStrip() throws {
        let shape = [
            CLLocationCoordinate2D(latitude: 46.74, longitude: 23.59),
            CLLocationCoordinate2D(latitude: 46.80, longitude: 23.60),
        ]
        let region = try #require(MKCoordinateRegion.fitting(
            shape, sheetCoverage: 0.5, heightPerWidth: phone.height / phone.width
        ))
        #expect(screenY(of: shape[1], in: region, size: phone) > 0)
        #expect(screenY(of: shape[0], in: region, size: phone) < 0.5)
    }

    @Test func fittingNothingIsNothing() {
        #expect(MKCoordinateRegion.fitting([], sheetCoverage: 0.5, heightPerWidth: 2) == nil)
    }
}
