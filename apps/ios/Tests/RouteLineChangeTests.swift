@testable import Busu
import CoreLocation
import MapKit
import Testing

/// The map rebuilds the open line only when the line itself changed: a bus
/// moving along it, or the screen redrawing around it, leaves it alone.
struct RouteLineChangeTests {
    private func shape(_ direction: Int, active: Bool, points: Int = 3, from latitude: Double = 46.77) -> RouteShape {
        RouteShape(
            coordinates: (0 ..< points).map { CLLocationCoordinate2D(latitude: latitude + Double($0) * 0.001, longitude: 23.6) },
            isActive: active,
            directionId: direction
        )
    }

    private func line(_ shapes: [RouteShape], route routeId: Int? = 25) -> RouteLineSnapshot? {
        RouteLineSnapshot(routeId: routeId, shapes: shapes)
    }

    private var bothWays: [RouteShape] {
        [shape(0, active: true), shape(1, active: false)]
    }

    @Test func nothingToDrawIsNoLine() {
        #expect(line([]) == nil)
        #expect(line(bothWays, route: nil) == nil)
        #expect(line([shape(0, active: true, points: 0)]) == nil)
    }

    @Test func theSameLineAgainChangesNothing() {
        #expect(RouteLineChange.between(nil, nil) == .none)
        #expect(RouteLineChange.between(line(bothWays), line(bothWays)) == .none)
    }

    @Test func aLineAppearsAndLeaves() {
        #expect(RouteLineChange.between(nil, line(bothWays)) == .add)
        #expect(RouteLineChange.between(line(bothWays), nil) == .remove)
    }

    @Test func anotherLineReplacesIt() {
        #expect(RouteLineChange.between(line(bothWays), line(bothWays, route: 24)) == .replace)
    }

    @Test func otherGeometryOnTheSameLineReplacesIt() {
        let rerouted = [shape(0, active: true, points: 5), shape(1, active: false)]
        #expect(RouteLineChange.between(line(bothWays), line(rerouted)) == .replace)
    }

    @Test func aDetourWithTheSameStartAndPointCountReplacesIt() {
        var detour = shape(0, active: true).coordinates
        detour[1].longitude += 0.002
        let rerouted = [RouteShape(coordinates: detour, isActive: true, directionId: 0), shape(1, active: false)]
        #expect(RouteLineChange.between(line(bothWays), line(rerouted)) == .replace)
    }

    @Test func flippingTheDirectionSwitchesIt() {
        let flipped = [shape(0, active: false), shape(1, active: true)]
        #expect(RouteLineChange.between(line(bothWays), line(flipped)) == .switchDirection)
    }

    @Test func aDirectionWhosePointsLoadLaterIsAdded() {
        let oneLoaded = [shape(0, active: true), shape(1, active: false, points: 0)]
        #expect(RouteLineChange.between(line(oneLoaded), line(bothWays)) == .addDirections([1]))
    }

    @Test func theActiveDirectionLoadingLaterIsAdded() {
        let inactiveOnly = [shape(0, active: true, points: 0), shape(1, active: false)]
        #expect(RouteLineChange.between(line(inactiveOnly), line(bothWays)) == .addDirections([0]))
    }

    @Test func aLaterDirectionThatAlsoFlipsTheActiveOneReplacesIt() {
        let oneLoaded = [shape(0, active: true), shape(1, active: false, points: 0)]
        let flipped = [shape(0, active: false), shape(1, active: true)]
        #expect(RouteLineChange.between(line(oneLoaded), line(flipped)) == .replace)
    }

    @Test func aBusAtEitherEndOfTheLineLeavesItAllUpcoming() {
        var coordinates = shape(0, active: true, points: 4).coordinates
        let line = ColoredPolyline(coordinates: &coordinates, count: coordinates.count)
        for end in [0, 3] {
            line.setBoundary(atPoint: end)
            #expect(line.boundaryPoint == 0)
        }
        line.setBoundary(atPoint: 2)
        #expect(line.boundaryPoint == 2)
    }

    @Test func theLineThinsAsTheMapZoomsOut() {
        #expect(RouteLineZoom(metersPerPoint: 2) == .street)
        #expect(RouteLineZoom(metersPerPoint: 5) == .district)
        #expect(RouteLineZoom(metersPerPoint: 15) == .city)
        #expect(RouteLineZoom.city.upcomingWidth < RouteLineZoom.district.upcomingWidth)
        #expect(RouteLineZoom.district.upcomingWidth < RouteLineZoom.street.upcomingWidth)
        #expect(RouteLineZoom.city.arrowSpacing > RouteLineZoom.street.arrowSpacing)
    }

    @Test func aMapRestingOnACutOffKeepsItsStep() {
        #expect(RouteLineZoom.street.moved(to: 5.2) == .street)
        #expect(RouteLineZoom.district.moved(to: 4.8) == .district)
        #expect(RouteLineZoom.street.moved(to: 6) == .district)
        #expect(RouteLineZoom.district.moved(to: 20) == .city)
        #expect(RouteLineZoom.city.moved(to: 3) == .street)
    }
}
