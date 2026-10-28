import CoreLocation
import MapKit
import Testing
@testable import Busu

struct VehicleClusterEngineTests {
    private let engine = VehicleClusterEngine()
    private let origin = CLLocationCoordinate2D(latitude: 46.7712, longitude: 23.6236)
    private let screenWidth = 393.0

    private func bus(_ id: String, east: Double = 0, north: Double = 0) -> Vehicle {
        let metersPerDegree = 111_320.0
        return Vehicle(
            _id: id,
            label: nil,
            latitude: origin.latitude + north / metersPerDegree,
            longitude: origin.longitude + east / (metersPerDegree * cos(origin.latitude * .pi / 180)),
            timestamp: nil,
            speed: nil,
            routeId: 1,
            tripId: nil,
            routeShortName: "1",
            routeColor: nil,
            routeType: 3,
            wheelchairAccessible: nil,
            bikeAccessible: nil
        )
    }

    /// Lays out `vehicles` on a phone-wide screen showing `metersAcross` of ground.
    private func ids(
        _ vehicles: [Vehicle],
        metersAcross: Double,
        selectedId: String? = nil,
        engine: VehicleClusterEngine = VehicleClusterEngine()
    ) -> [String] {
        let width = metersAcross * MKMapPointsPerMeterAtLatitude(origin.latitude)
        let center = MKMapPoint(origin)
        let rect = MKMapRect(x: center.x - width / 2, y: center.y - width, width: width, height: width * 2)
        return engine
            .clusterItems(for: vehicles, in: rect, zoomScale: screenWidth / width, selectedId: selectedId)
            .map(\.id)
    }

    @Test func busesAtYourStopStaySoloAtTheLocateZoom() {
        let vehicles = [bus("a"), bus("b", east: 40)]
        #expect(ids(vehicles, metersAcross: 250) == ["v-a", "v-b"])
    }

    @Test func coLocatedBusesStaySoloPastTheCutOff() {
        let vehicles = [bus("a"), bus("b"), bus("c", north: 5)]
        #expect(ids(vehicles, metersAcross: 400) == ["v-a", "v-b", "v-c"])
    }

    @Test func aTerminusCollapsesZoomedOut() {
        let vehicles = (0 ..< 10).map { bus("t\($0)", east: Double($0 % 5) * 8, north: Double($0 / 5) * 8) }
        #expect(ids(vehicles, metersAcross: 2600) == ["c-t0"])
    }

    @Test func nearlyTouchingBusesSplitBeforeTheCutOff() {
        // ~1.5 m/pt: the old flat 76 pt radius merged these, the taper does not
        let vehicles = [bus("a"), bus("b", east: 80)]
        #expect(ids(vehicles, metersAcross: 590) == ["v-a", "v-b"])
    }

    @Test func selectedBusStaysSoloInsideAPileUp() {
        let vehicles = [bus("a"), bus("b", east: 5), bus("c", east: 10)]
        #expect(ids(vehicles, metersAcross: 2600, selectedId: "b") == ["c-a", "v-b"])
    }

    @Test func aRaisedCutOffKeepsBusesSoloFurtherOut() {
        // ~1.5 m/pt: past the shipping cut-off, inside a raised one
        let vehicles = [bus("a"), bus("b", east: 20)]
        #expect(ids(vehicles, metersAcross: 590) == ["c-a"])
        #expect(ids(vehicles, metersAcross: 590, engine: VehicleClusterEngine(soloBelowMetersPerPoint: 1.6)) == ["v-a", "v-b"])
    }

    @Test func metersPerPointReadsTheZoom() {
        let width = 470 * MKMapPointsPerMeterAtLatitude(origin.latitude)
        let center = MKMapPoint(origin)
        let rect = MKMapRect(x: center.x - width / 2, y: center.y - width / 2, width: width, height: width)
        let metersPerPoint = VehicleClusterEngine.metersPerPoint(in: rect, zoomScale: screenWidth / width)
        #expect(abs(metersPerPoint * screenWidth - 470) < 1)
        #expect(!engine.isSolo(atMetersPerPoint: engine.soloBelowMetersPerPoint))
        #expect(engine.isSolo(atMetersPerPoint: engine.soloBelowMetersPerPoint - 0.01))
    }

    @Test func radiusTapersTowardsTheCutOff() {
        let cutOff = engine.soloBelowMetersPerPoint
        #expect(engine.mergeRadius(atMetersPerPoint: cutOff) == 44)
        #expect(engine.mergeRadius(atMetersPerPoint: cutOff * 2) == 60)
        #expect(engine.mergeRadius(atMetersPerPoint: cutOff * 4) == 76)
        #expect(engine.mergeRadius(atMetersPerPoint: cutOff * 64) == 76)
    }
}
