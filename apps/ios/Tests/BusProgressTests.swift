@testable import Busu
import CoreLocation
import Testing

/// Which stops a live bus has left behind, on a straight north-bound line
/// with a stop every ~445 m.
struct BusProgressTests {
    private let stops = (0 ..< 4).map { index in
        PlainStopWithTime(
            _id: "s\(index)", stopId: index, stopName: "Stop \(index)", stopDesc: nil,
            stopLat: 46.77 + Double(index) * 0.004, stopLon: 23.59,
            locationType: nil, stopCode: nil, arrivalTime: nil, sequence: index
        )
    }

    private func progress(_ latitude: Double, _ longitude: Double = 23.59, after previous: BusProgress? = nil) -> BusProgress? {
        stops.busProgress(at: CLLocationCoordinate2D(latitude: latitude, longitude: longitude), previous: previous)
    }

    @Test func standingAtAStop() {
        #expect(progress(46.774) == .at(1))
        #expect(progress(46.7742, 23.5902) == .at(1))
    }

    @Test func betweenTwoStops() {
        #expect(progress(46.7755) == .between(after: 1))
        #expect(progress(46.7725, 23.5905) == .between(after: 0))
    }

    @Test func beyondTheEnds() {
        #expect(progress(46.76) == .at(0))
        #expect(progress(46.80) == .at(3))
    }

    @Test func passedCount() {
        #expect(BusProgress.at(2).passedCount == 2)
        #expect(BusProgress.between(after: 2).passedCount == 3)
    }

    @Test func noStops() {
        #expect([PlainStopWithTime]().busProgress(at: CLLocationCoordinate2D(latitude: 46.77, longitude: 23.59)) == nil)
    }

    /// ~55 m past stop 1: outside its 40 m, inside the 60 m it takes to leave.
    @Test func staysAtAStopUntilClearlyAway() {
        #expect(progress(46.7745) == .between(after: 1))
        #expect(progress(46.7745, after: .at(1)) == .at(1))
        #expect(progress(46.7747, after: .at(1)) == .between(after: 1))
    }

    @Test func aStopItLeftDoesNotTakeItBack() {
        #expect(progress(46.7742, after: .between(after: 1)) == .between(after: 1))
        #expect(progress(46.7738, after: .between(after: 1)) == .between(after: 1))
    }

    @Test func aPositionFarBehindMovesItBack() {
        #expect(progress(46.771, after: .between(after: 2)) == .between(after: 0))
    }

    /// Out along a street and back along it: the legs 0→1 and 2→3 overlap.
    @Test func onAStreetTakenBothWaysItKeepsItsDirection() {
        let there = [(46.770, 23.59), (46.774, 23.59), (46.774, 23.5905), (46.770, 23.5905)]
        let loop = there.enumerated().map { index, point in
            PlainStopWithTime(
                _id: "l\(index)", stopId: index, stopName: "Stop \(index)", stopDesc: nil,
                stopLat: point.0, stopLon: point.1,
                locationType: nil, stopCode: nil, arrivalTime: nil, sequence: index
            )
        }
        // nearer the way out than the way back, by a few metres
        let bus = CLLocationCoordinate2D(latitude: 46.772, longitude: 23.5902)
        #expect(loop.busProgress(at: bus) == .between(after: 0))
        #expect(loop.busProgress(at: bus, previous: .between(after: 2)) == .between(after: 2))
        #expect(loop.busProgress(at: bus, previous: .between(after: 0)) == .between(after: 0))
        // on its way out, read a few metres nearer the way back
        let drifted = CLLocationCoordinate2D(latitude: 46.772, longitude: 23.5903)
        #expect(loop.busProgress(at: drifted) == .between(after: 2))
        #expect(loop.busProgress(at: drifted, previous: .between(after: 0)) == .between(after: 0))
    }

    /// Stops 1 and 2 only ~55 m apart: at stop 2 the bus is still within stop 1's hold.
    @Test func leavesAStopForTheNextOneStandingClose() {
        let close = [46.770, 46.774, 46.7745, 46.778].enumerated().map { index, latitude in
            PlainStopWithTime(
                _id: "c\(index)", stopId: index, stopName: "Stop \(index)", stopDesc: nil,
                stopLat: latitude, stopLon: 23.59,
                locationType: nil, stopCode: nil, arrivalTime: nil, sequence: index
            )
        }
        let atSecond = CLLocationCoordinate2D(latitude: 46.7745, longitude: 23.59)
        #expect(close.busProgress(at: atSecond, previous: .at(1)) == .at(2))
    }

    @Test func aSettledAnswerStaysTheSame() {
        for latitude in stride(from: 46.769, through: 46.783, by: 0.0003) {
            var previous: BusProgress?
            for _ in 0 ..< 2 {
                previous = progress(latitude, after: previous)
            }
            #expect(progress(latitude, after: previous) == previous)
        }
    }
}
