@testable import Busu
import MapKit
import Testing

/// The map's sheet is a stack of stations and lines, and the map shows the
/// buses of whichever is on top.
@MainActor
struct MapPathTests {
    private let station = PlainStop(
        _id: "", stopId: 7, stopName: "Memorandumului", stopDesc: nil,
        stopLat: 46.77, stopLon: 23.58, locationType: nil, stopCode: nil
    )

    private let otherStation = PlainStop(
        _id: "", stopId: 9, stopName: "Piața Unirii", stopDesc: nil,
        stopLat: 46.769, stopLon: 23.59, locationType: nil, stopCode: nil
    )

    private func bus(_ id: String, line routeId: Int) -> Vehicle {
        Vehicle(
            _id: id, label: nil, latitude: 46.78, longitude: 23.6, timestamp: nil, speed: nil,
            routeId: routeId, tripId: nil, routeShortName: "\(routeId)", routeColor: nil, routeType: 3,
            wheelchairAccessible: nil, bikeAccessible: nil
        )
    }

    private func line(_ routeId: Int) -> Route {
        Route(local: LocalRoute(routeId: routeId, agencyId: 2, shortName: "\(routeId)", longName: "Line \(routeId)", routeType: 3))
    }

    private var fleet: [Vehicle] {
        [bus("a", line: 25), bus("b", line: 25), bus("c", line: 30)]
    }

    private func shown(
        _ path: [MapDestination], arriving: [Int: Set<String>] = [:], hidesVehicles: Bool = false
    ) -> [String] {
        MapVehicleFilter(hidesVehicles: hidesVehicles, path: path, stationVehicleIds: arriving)(fleet).map(\.id)
    }

    // MARK: - Which buses the map shows

    @Test func nothingOpenShowsEveryBus() {
        #expect(shown([]) == ["a", "b", "c"])
    }

    @Test func anOpenStationShowsOnlyTheBusesHeadingToIt() {
        #expect(shown([.station(station)], arriving: [7: ["a", "c"]]) == ["a", "c"])
    }

    @Test func aStationWithNoLiveArrivalsShowsNoBus() {
        #expect(shown([.station(station)], arriving: [7: []]).isEmpty)
    }

    @Test func aLineOnTopOfAStationWins() {
        let line = RouteSelection(vehicle: bus("c", line: 30))
        #expect(shown([.station(station), .line(line)], arriving: [7: ["a"]]) == ["c"])
    }

    @Test func aStationOnTopOfALineShowsItsOwnBuses() {
        let line = RouteSelection(vehicle: bus("c", line: 30))
        #expect(shown([.line(line), .station(station)], arriving: [7: ["a"]]) == ["a"])
    }

    @Test func aStationStillLoadingKeepsWhatWasShownUnderIt() {
        let line = RouteSelection(vehicle: bus("a", line: 25))
        #expect(shown([.station(station)]) == ["a", "b", "c"])
        #expect(shown([.line(line), .station(station)]) == ["a", "b"])
    }

    @Test func theOverrideHidesEveryBusWhateverIsOpen() {
        let line = RouteSelection(vehicle: bus("a", line: 25))
        #expect(shown([], hidesVehicles: true).isEmpty)
        #expect(shown([.line(line)], hidesVehicles: true).isEmpty)
        #expect(shown([.station(station)], arriving: [7: ["a"]], hidesVehicles: true).isEmpty)
    }

    // MARK: - The tapped bus's minutes to its stops

    @Test func theTappedBussMinutesToEveryStopAheadFollowItThroughADroppedFeed() async {
        let map = MapViewModel()
        map.selectVehicle(bus("a", line: 25))
        let feeds = Feeds()
        let follow = Task { await map.followTappedBus(feeds.source) }

        await until { feeds.all.count == 1 }
        #expect(feeds.vehicleIds == ["a"])
        feeds.all[0].yield([BusStopEta(stopId: 7, etaMinutes: 2), BusStopEta(stopId: 8, etaMinutes: 5)])
        await until { map.routeStopMinutes == [7: 2, 8: 5] }

        // past stop 7
        feeds.all[0].yield([BusStopEta(stopId: 8, etaMinutes: 4)])
        await until { map.routeStopMinutes == [8: 4] }

        // dropped: the last answer stays up while it resubscribes
        feeds.all[0].finish(throwing: CancellationError())
        await until { feeds.all.count == 2 }
        #expect(map.routeStopMinutes == [8: 4])
        feeds.all[1].yield([BusStopEta(stopId: 8, etaMinutes: 3)])
        await until { map.routeStopMinutes == [8: 3] }

        follow.cancel()
        await follow.value
    }

    @Test func anotherTappedBusStartsWithNoMinutesUntilItsOwnArrive() async {
        let map = MapViewModel()
        let feeds = Feeds()
        map.selectVehicle(bus("a", line: 25))
        let first = Task { await map.followTappedBus(feeds.source) }
        await until { feeds.all.count == 1 }
        feeds.all[0].yield([BusStopEta(stopId: 7, etaMinutes: 2)])
        await until { map.routeStopMinutes == [7: 2] }

        first.cancel()
        map.selectVehicle(bus("b", line: 25))
        let second = Task { await map.followTappedBus(feeds.source) }
        await until { feeds.all.count == 2 }
        #expect(feeds.vehicleIds == ["a", "b"])
        #expect(map.routeStopMinutes.isEmpty)

        second.cancel()
        await first.value
        await second.value
    }

    @Test func aStationOverTheBussLineKeepsTheLineSheetsMinutesLiveUntilTheLineCloses() async {
        let map = MapViewModel()
        let feeds = Feeds()
        map.selectVehicle(bus("a", line: 25))
        let follow = Task { await map.followTappedBus(feeds.source) }
        await until { feeds.all.count == 1 }
        feeds.all[0].yield([BusStopEta(stopId: 7, etaMinutes: 2)])
        await until { map.routeStopMinutes == [7: 2] }

        // the same bus is followed, so the screen's task doesn't restart
        map.pushStation(station, from: .line)
        #expect(map.followedVehicleId == "a")

        // the map's labels go with the line, the covered sheet keeps its numbers
        #expect(map.routeStopMinutes.isEmpty)
        #expect(map.stopMinutes(of: "a") == [7: 2])
        feeds.all[0].yield([BusStopEta(stopId: 7, etaMinutes: 1)])
        await until { map.stopMinutes(of: "a") == [7: 1] }

        // tapped again later, the bus starts with no minutes
        follow.cancel()
        await follow.value
        map.close()
        #expect(map.followedVehicleId == nil)
        await map.followTappedBus(feeds.source)
        #expect(map.stopMinutes(of: "a").isEmpty)
    }

    // MARK: - Moving through the stack

    @Test func aBusInAStationPushesItsLineAndBackReturnsToTheStation() {
        let map = MapViewModel()
        map.selectStation(station)
        map.stationVehiclesChanged(["a"], at: 7)
        #expect(map.selectedStopId == 7)

        map.selectVehicle(bus("a", line: 25))
        #expect(map.path.count == 2)
        #expect(map.selection?.tappedVehicleId == "a")
        #expect(map.selectedStopId == nil)

        map.pop()
        #expect(map.path == [.station(station)])
        #expect(map.selection == nil)
        #expect(map.stationVehicleIds == [7: ["a"]])
    }

    @Test func aStopOnALinePushesItsStationAndCloseClearsEverything() {
        let map = MapViewModel()
        map.selectVehicle(bus("a", line: 25))
        map.pushStation(station, from: .line)
        map.stationVehiclesChanged(["c"], at: 7)
        #expect(map.path.count == 2)
        #expect(map.selectedStopId == 7)

        map.close()
        #expect(map.path.isEmpty)
        #expect(map.stationVehicleIds.isEmpty)
    }

    @Test func anotherBusOfTheLineOnTopTakesItsPlace() {
        let map = MapViewModel()
        map.selectVehicle(bus("a", line: 25))
        map.selectVehicle(bus("b", line: 25))
        #expect(map.path.count == 1)
        #expect(map.selection?.tappedVehicleId == "b")

        map.selectVehicle(bus("c", line: 30))
        #expect(map.path.count == 2)
    }

    @Test func aStationFromOffTheMapReplacesWhatWasOpen() {
        let map = MapViewModel()
        map.selectVehicle(bus("a", line: 25))
        map.openStation(station, from: .search)
        #expect(map.path == [.station(station)])
    }

    @Test func aLineFromOffTheMapReplacesWhatWasOpenOnItsDirection() {
        let map = MapViewModel()
        map.selectVehicle(bus("a", line: 25))
        map.pushStation(station, from: .line)
        map.openLine(line(30), direction: 1, from: .schedules)
        #expect(map.path.count == 1)
        #expect(map.selection?.routeId == 30)
        #expect(map.selection?.direction == 1)
        #expect(map.details.direction == 1)

        map.pushStation(station, from: .line)
        map.pop()
        #expect(map.selection?.direction == 1)
    }

    @Test func aLineReopenedOnAnotherDirectionIsANewScreen() {
        let onward = MapDestination.line(RouteSelection(route: line(30), direction: 0))
        let back = MapDestination.line(RouteSelection(route: line(30), direction: 1))
        let anyBus = MapDestination.line(RouteSelection(vehicle: bus("a", line: 30)))
        let otherBus = MapDestination.line(RouteSelection(vehicle: bus("c", line: 30)))
        #expect(onward.screenID != back.screenID)
        #expect(anyBus.screenID == otherBus.screenID)
    }

    @Test func aPinTappedOverAStationTakesItsPlace() {
        let map = MapViewModel()
        map.selectStation(station)
        map.selectStation(otherStation)
        #expect(map.path == [.station(otherStation)])
        #expect(map.selectedStopId == 9)
    }

    @Test func aPinTappedOverALinePushesSoBackReturnsToTheLine() {
        let map = MapViewModel()
        map.selectVehicle(bus("a", line: 25))
        map.selectStation(station)
        map.selectStation(otherStation)
        #expect(map.path.count == 2)
        #expect(map.selectedStopId == 9)

        map.pop()
        #expect(map.selection?.routeId == 25)
    }

    @Test func aBackSwipeReportedByTheStackPops() {
        let map = MapViewModel()
        map.selectStation(station)
        map.selectVehicle(bus("a", line: 25))
        map.setPushed([])
        #expect(map.path == [.station(station)])
    }

    @Test func backRestoresTheCameraTheScreenWasLeftAt() {
        let map = MapViewModel()
        let before = map.region.center
        map.selectStation(station)
        #expect(map.region.center.latitude == before.latitude)

        map.selectVehicle(bus("a", line: 25))
        #expect(map.region.center.latitude != before.latitude)

        map.pop()
        #expect(map.region.center.latitude == before.latitude)
        #expect(map.region.center.longitude == before.longitude)
    }

    @Test func aStationOnTopLiftsTheSheetOffTheLinesPeek() {
        let map = MapViewModel()
        map.selectVehicle(bus("a", line: 25))
        map.routeDetent = map.lowDetent
        map.pushStation(station, from: .line)
        #expect(map.routeDetent == .medium)
    }

    @Test func aStationPeeksAsThePillAndBackLandsOnTheLinesPeek() {
        let map = MapViewModel()
        map.selectVehicle(bus("a", line: 25))
        map.linePeekHeightChanged(171)
        map.pushStation(station, from: .line)
        #expect(map.lowDetent == .height(SheetPill.detent))

        map.routeDetent = map.lowDetent
        map.pop()
        #expect(map.routeDetent == .height(171))
    }

    /// The sheet keeps its shape as it slides away: closing from the pill
    /// leaves the detents and the selection where they were.
    @Test func closingFromThePillKeepsTheSheetAtThePill() {
        let map = MapViewModel()
        map.selectVehicle(bus("a", line: 25))
        map.linePeekHeightChanged(171)
        map.pushStation(station, from: .line)
        map.routeDetent = map.lowDetent

        map.close()
        #expect(map.lowDetent == .height(SheetPill.detent))
        #expect(map.routeDetent == .height(SheetPill.detent))
    }
}

/// The bus stop minutes feeds handed out so far, answered by the test.
@MainActor
private final class Feeds {
    var all: [AsyncThrowingStream<[BusStopEta], Error>.Continuation] = []
    var vehicleIds: [String] = []

    var source: BusStopEtasSource {
        BusStopEtasSource { vehicleId in
            let (stream, feed) = AsyncThrowingStream<[BusStopEta], Error>.makeStream()
            self.vehicleIds.append(vehicleId)
            self.all.append(feed)
            return stream
        }
    }
}

private func until(_ condition: () -> Bool) async {
    for _ in 0 ..< 500 where !condition() {
        try? await Task.sleep(for: .milliseconds(10))
    }
    #expect(condition())
}
